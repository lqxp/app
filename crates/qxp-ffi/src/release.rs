//! The installer's side of the app updater: the same checks as
//! `qxp_core::update` (index signed under a root-certified delegation,
//! rollback, expiry, minimum version, AppRelease entry in a witnessed log
//! head, size and SHA-512), from our server only.
//!
//! The artifact either comes from our server in chunks or from a file the
//! user picked (downloaded by hand from a mirror). The picked file is first
//! copied next to the download, then hashed, then installed from that copy,
//! so a file changed after the check is never the one installed.

use std::cell::RefCell;
use std::io::Write as _;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicU8, Ordering};
use std::sync::Mutex;

use async_trait::async_trait;
use futures::future::LocalBoxFuture;
use qxp_core::client::{Platform, Socket};
use qxp_core::release::{AppPlatform, Delegation, IndexFault, SignedIndex, DELEGATION_SIG_CONTEXT};
use qxp_core::sig::{verify_identity, SLHDSA_PK_LEN};
use qxp_core::translog::WitnessPolicy;
use qxp_core::update::{sha512_file, Installer, Offer, UpdateError, UpdateFault, UpdateState, Updater, UpdaterConfig, VerifiedArtifact};
use qxp_core::CoreError;

use crate::{endpoints, platform, Network, PowMeter, QxpError};

/// What the signed index says about the newer release for this computer.
#[derive(uniffi::Record, Clone, Debug, PartialEq, Eq)]
pub struct ReleaseOffer {
    pub version: String,
    pub size: u64,
    /// Lowercase hex.
    pub sha512: String,
    pub seq: u64,
    pub expires_ms: u64,
    /// The installed version is below the index's minimum.
    pub required: bool,
}

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum ReleaseError {
    /// A check failed; `code` is [`UpdateFault::name`]. Nothing was
    /// accepted and nothing may be installed.
    #[error("refused: {code}")]
    Refused { code: String },
    #[error("network: {reason}")]
    Network { reason: String },
    #[error("file: {reason}")]
    Io { reason: String },
    /// [`ReleaseCheck::check`] found no offer to act on.
    #[error("no checked release")]
    NoOffer,
    #[error("{reason}")]
    Other { reason: String },
}

impl From<UpdateError> for ReleaseError {
    fn from(e: UpdateError) -> Self {
        match e {
            UpdateError::Refused(fault) => refused(fault),
            UpdateError::Core(CoreError::Network(reason)) => Self::Network { reason: reason.to_owned() },
            UpdateError::Core(CoreError::Timeout) => Self::Network { reason: "timeout".to_owned() },
            UpdateError::Core(e) => Self::Other { reason: e.to_string() },
            UpdateError::Io(kind) => Self::Io { reason: kind.to_string() },
        }
    }
}

impl From<QxpError> for ReleaseError {
    fn from(e: QxpError) -> Self {
        Self::Other { reason: e.to_string() }
    }
}

impl From<std::io::Error> for ReleaseError {
    fn from(e: std::io::Error) -> Self {
        Self::Io { reason: e.kind().to_string() }
    }
}

fn refused(fault: UpdateFault) -> ReleaseError {
    ReleaseError::Refused { code: fault.name().to_owned() }
}

/// How far [`ReleaseCheck::check`] got: the index arrived, then the
/// updater asked for the log head, which it does only after the index
/// verified.
pub const STAGE_CONNECTING: u8 = 0;
pub const STAGE_INDEX_RECEIVED: u8 = 1;
pub const STAGE_INDEX_VERIFIED: u8 = 2;

/// Keeps the index bytes the updater fetched, so the offer can show its
/// sequence number and expiry, and records the stage. Everything else
/// passes through.
struct Recorder<'a> {
    net: &'a dyn Platform,
    index: RefCell<Option<Vec<u8>>>,
    stage: &'a AtomicU8,
}

#[async_trait(?Send)]
impl Platform for Recorder<'_> {
    async fn connect(&self, url: &str) -> qxp_core::Result<Box<dyn Socket>> {
        self.net.connect(url).await
    }

    async fn http_get(&self, url: &str) -> qxp_core::Result<Vec<u8>> {
        if url.contains("/head?") {
            self.stage.store(STAGE_INDEX_VERIFIED, Ordering::Relaxed);
        }
        let bytes = self.net.http_get(url).await?;
        if url.ends_with("/app/index") {
            self.stage.store(STAGE_INDEX_RECEIVED, Ordering::Relaxed);
            *self.index.borrow_mut() = Some(bytes.clone());
        }
        Ok(bytes)
    }

    fn now_ms(&self) -> u64 {
        self.net.now_ms()
    }

    fn sleep(&self, ms: u64) -> LocalBoxFuture<'static, ()> {
        self.net.sleep(ms)
    }
}

/// Moves the verified file to its final name; the caller installs it.
struct Keep(Option<PathBuf>);

impl Installer for Keep {
    fn install(&mut self, artifact: VerifiedArtifact) -> qxp_core::Result<()> {
        self.0 = Some(artifact.path().to_path_buf());
        Ok(())
    }
}

struct Inner {
    updater: Updater,
    offer: Option<Offer>,
}

/// One check-then-install run. Calls block: the installer runs them off
/// its UI thread.
#[derive(uniffi::Object)]
pub struct ReleaseCheck {
    net: Box<dyn Platform + Send + Sync>,
    inner: Mutex<Inner>,
    stage: AtomicU8,
    root_key: [u8; SLHDSA_PK_LEN],
}

/// Refusal code of an index whose delegation the root did not sign (the
/// updater folds it into `app-index-bad-signature`).
pub const BAD_DELEGATION: &str = "app-index-bad-delegation";

fn block_on<T>(work: impl std::future::Future<Output = T>) -> Result<T, ReleaseError> {
    let runtime = tokio::runtime::Builder::new_current_thread()
        .enable_all()
        .build()
        .map_err(|e| ReleaseError::Other { reason: e.to_string() })?;
    Ok(runtime.block_on(tokio::task::LocalSet::new().run_until(work)))
}

impl ReleaseCheck {
    fn with(net: Box<dyn Platform + Send + Sync>, config: UpdaterConfig, state: UpdateState) -> Self {
        Self {
            root_key: config.root_key,
            net,
            inner: Mutex::new(Inner {
                updater: Updater::new(config, state),
                offer: None,
            }),
            stage: AtomicU8::new(STAGE_CONNECTING),
        }
    }

    fn delegation_verifies(&self, recorder: &Recorder<'_>) -> bool {
        let index = recorder.index.borrow();
        let Some(index) = index.as_deref().and_then(|bytes| SignedIndex::decode(bytes).ok()) else {
            return false;
        };
        let d = &index.delegation;
        let message = Delegation::signed_message(&self.root_key, &d.online_key, d.not_after_ms);
        verify_identity(&self.root_key, &message, DELEGATION_SIG_CONTEXT, &d.root_signature).is_ok()
    }

    fn lock(&self) -> Result<std::sync::MutexGuard<'_, Inner>, ReleaseError> {
        self.inner.lock().map_err(|_| ReleaseError::Other { reason: "poisoned".to_owned() })
    }
}

#[uniffi::export]
impl ReleaseCheck {
    /// `signed_config`: the server's signed configuration (Vitrine URL, log
    /// and witness keys); `root_key`: the pinned offline root; `state`: the
    /// bytes of [`Self::state`] from the last run, or empty.
    #[uniffi::constructor]
    pub fn new(signed_config: Vec<u8>, root_key: Vec<u8>, platform_name: String, installed_version: String, state: Vec<u8>, network: Network) -> Result<Self, ReleaseError> {
        let config = endpoints(&signed_config)?;
        let root_key: [u8; SLHDSA_PK_LEN] = root_key.try_into().map_err(|_| ReleaseError::Other { reason: "root key".to_owned() })?;
        let platform_kind = AppPlatform::from_name(&platform_name).ok_or(ReleaseError::Other { reason: "platform".to_owned() })?;
        let state = if state.is_empty() { UpdateState::default() } else { UpdateState::decode(&state).map_err(|e| ReleaseError::Other { reason: e.to_string() })? };
        let log_key = base64_decode(&config.log_key)?;
        let witnesses = WitnessPolicy::new(&config.witnesses, config.witness_threshold).map_err(|e| ReleaseError::Other { reason: e.to_string() })?;
        let net = platform(network, &config, std::sync::Arc::new(PowMeter::default()))?;
        Ok(Self::with(
            Box::new(net),
            UpdaterConfig {
                vitrine_url: config.vitrine_url.clone(),
                root_key,
                log_key,
                witnesses,
                platform: platform_kind,
                installed_version,
            },
            state,
        ))
    }

    /// Fetches and checks the index and the log entry. `None`: nothing
    /// newer than the installed version (a lower one is never offered).
    pub fn check(&self) -> Result<Option<ReleaseOffer>, ReleaseError> {
        let mut inner = self.lock()?;
        // A failed check leaves nothing to download or install.
        inner.offer = None;
        self.stage.store(STAGE_CONNECTING, Ordering::Relaxed);
        let recorder = Recorder { net: self.net.as_ref(), index: RefCell::new(None), stage: &self.stage };
        let offer = match block_on(inner.updater.check(&recorder))? {
            Ok(offer) => offer,
            // Say which link broke: the root's certificate of the release
            // key, or the release key's signature of the list.
            Err(UpdateError::Refused(UpdateFault::Index(IndexFault::BadSignature))) if !self.delegation_verifies(&recorder) => {
                return Err(ReleaseError::Refused { code: BAD_DELEGATION.to_owned() });
            }
            Err(e) => return Err(e.into()),
        };
        inner.offer = offer.clone();
        let Some(offer) = offer else { return Ok(None) };
        // The updater accepted these bytes; decoding them again cannot fail.
        let index = recorder.index.borrow().as_deref().map(SignedIndex::decode).transpose().map_err(|e| ReleaseError::Other { reason: e.to_string() })?;
        let index = index.ok_or(ReleaseError::NoOffer)?;
        let artifact = offer.artifact();
        Ok(Some(ReleaseOffer {
            version: artifact.version.clone(),
            size: artifact.size,
            sha512: hex(&artifact.sha512.0),
            seq: index.body.seq,
            expires_ms: index.body.expires_ms,
            required: offer.required(),
        }))
    }

    /// Downloads the checked release into `partial` (resuming what is
    /// there) and returns it once its size and SHA-512 match.
    pub fn download(&self, partial: String) -> Result<String, ReleaseError> {
        let mut inner = self.lock()?;
        let offer = inner.offer.clone().ok_or(ReleaseError::NoOffer)?;
        let mut keep = Keep(None);
        let path = PathBuf::from(&partial);
        block_on(inner.updater.download(self.net.as_ref(), &offer, &path, &mut keep))??;
        keep.0.map(|p| p.to_string_lossy().into_owned()).ok_or(ReleaseError::NoOffer)
    }

    /// The checked release from a file the user picked: copied to `copy`,
    /// then held to the same size and SHA-512 as a download.
    pub fn use_file(&self, file: String, copy: String) -> Result<String, ReleaseError> {
        let inner = self.lock()?;
        let offer = inner.offer.as_ref().ok_or(ReleaseError::NoOffer)?;
        let artifact = offer.artifact();
        let copy = Path::new(&copy);
        let copied = copy_bounded(Path::new(&file), copy, artifact.size)?;
        if copied != artifact.size || !sha512_file(copy)?.matches(&artifact.sha512) {
            std::fs::remove_file(copy)?;
            return Err(refused(UpdateFault::HashMismatch));
        }
        Ok(copy.to_string_lossy().into_owned())
    }

    /// Where a running or failed [`Self::check`] is: `STAGE_*`.
    pub fn stage(&self) -> u8 {
        self.stage.load(Ordering::Relaxed)
    }

    /// The state to keep for the next run (rollback protection).
    pub fn state(&self) -> Result<Vec<u8>, ReleaseError> {
        self.lock()?.updater.state().encode().map_err(|e| ReleaseError::Other { reason: e.to_string() })
    }
}

/// Copies at most `limit + 1` bytes: one more than expected is enough to
/// refuse the file without reading a huge one to the end.
fn copy_bounded(from: &Path, to: &Path, limit: u64) -> Result<u64, ReleaseError> {
    use std::io::Read as _;
    let source = std::fs::File::open(from)?;
    let mut out = std::fs::OpenOptions::new().write(true).create(true).truncate(true).open(to)?;
    let copied = std::io::copy(&mut source.take(limit.saturating_add(1)), &mut out)?;
    out.flush()?;
    out.sync_all()?;
    Ok(copied)
}

fn base64_decode(text: &str) -> Result<Vec<u8>, ReleaseError> {
    use base64::Engine as _;
    base64::engine::general_purpose::STANDARD.decode(text).map_err(|_| ReleaseError::Other { reason: "log key".to_owned() })
}

fn hex(bytes: &[u8]) -> String {
    bytes.iter().map(|b| format!("{b:02x}")).collect()
}
