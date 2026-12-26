//! A throwaway `qxp serve` on 127.0.0.1 with its own database and roles,
//! shared by the integration tests and the `qxp-local-server` tool.
//! Needs PostgreSQL (`QXP_TEST_POSTGRES_URL`, a role that may create
//! databases and roles) and the `qxp` binary (`QXP_BIN`, or the one built
//! next to the running executable).

use std::net::TcpListener;
use std::path::{Path, PathBuf};
use std::process::{Child, Command, Stdio};
use std::time::{Duration, Instant};

/// App release root for `qxp serve` `app_release_root`: a well-formed SLH-DSA-SHA2-128s public key.
/// Zero key for tests that do not publish app releases; matching key for `release.rs`.
pub const RELEASE_ROOT_ZERO: [u8; 32] = [0; 32];

pub const DEADLINE: Duration = Duration::from_secs(120);

fn qxp_bin() -> PathBuf {
    if let Some(bin) = std::env::var_os("QXP_BIN") {
        return bin.into();
    }
    // target/<profile>/deps/<test> or target/<profile>/<tool> -> target/<profile>/qxp
    let exe = std::env::current_exe().unwrap();
    let dirs = [exe.parent(), exe.parent().and_then(Path::parent)];
    let found = dirs.into_iter().flatten().map(|d| d.join("qxp")).find(|b| b.is_file());
    found.unwrap_or_else(|| panic!("no qxp binary next to {}: build it in lqxp (cargo build -p qxp-planes) and set QXP_BIN", exe.display()))
}

fn free_port() -> u16 {
    TcpListener::bind("127.0.0.1:0").unwrap().local_addr().unwrap().port()
}

fn run(cmd: &mut Command) -> String {
    let out = cmd.output().unwrap();
    let stdout = String::from_utf8_lossy(&out.stdout).into_owned();
    assert!(out.status.success(), "{cmd:?}: {stdout}{}", String::from_utf8_lossy(&out.stderr));
    stdout
}

/// A throwaway server: its database, roles and process go away on drop.
pub struct Server {
    process: Child,
    dir: PathBuf,
    admin: String,
    database: String,
    prefix: String,
    pub signed_config: Vec<u8>,
    /// Plain TCP port of the relay's native media streams.
    #[allow(dead_code, reason = "the qxp-local-server tool does not read it")]
    pub native_port: u16,
    /// Where the Vitrine serves app releases from (`app_release_dir`).
    #[allow(dead_code, reason = "only the release tests read it")]
    pub release_dir: PathBuf,
    #[allow(dead_code, reason = "only the release tests read it")]
    pub planes: PathBuf,
    #[allow(dead_code, reason = "only the release tests read it")]
    pub bin: PathBuf,
    /// The admin listener (`http://127.0.0.1:port`) and the operator key
    /// file (32-byte seed), with [`Server::start_with_admin`] only.
    #[allow(dead_code, reason = "only the admin tests read it")]
    pub operator: Option<(String, PathBuf)>,
}

impl Server {
    /// `pow_bits`: difficulty of the registration proof of work.
    #[allow(dead_code, reason = "the admin tests start the server with an operator key")]
    pub fn start(pow_bits: u8) -> Self {
        Self::launch(pow_bits, false, "")
    }

    /// [`Server::start`] with a matching `app_release_root` (app release root public key).
    #[allow(dead_code, reason = "only the release test uses it, and every test target compiles this module")]
    pub fn start_with_release_root(pow_bits: u8, release_root: [u8; 32]) -> Self {
        Self::launch_root(pow_bits, false, "", release_root)
    }

    /// [`Server::start`] whose clients send a changed profile within 0 to 2 s
    /// (the configuration's `profileDelayMs`), so a test need not wait up to
    /// 30 minutes; the delay stays random in the window.
    #[allow(dead_code, reason = "only the profile tests start it")]
    pub fn start_fast_profiles(pow_bits: u8) -> Self {
        Self::launch(pow_bits, false, "\"profileDelayMs\":[0,2000],")
    }

    /// [`Server::start`] whose clients refill an empty wallet within 0 to
    /// 1 s and use it 1 to 2 s later, both still random.
    #[allow(dead_code, reason = "only the unit test of the feed tokens starts it")]
    pub fn start_fast_refills(pow_bits: u8) -> Self {
        Self::launch(pow_bits, false, "\"refillDelayMs\":[0,1000],\"flushDelayMs\":[1000,2000],")
    }

    /// [`Server::start`] with an operator key and the admin listener.
    #[allow(dead_code, reason = "only the admin tests start it")]
    pub fn start_with_admin(pow_bits: u8) -> Self {
        Self::launch(pow_bits, true, "")
    }

    fn launch(pow_bits: u8, with_admin: bool, delays: &str) -> Self {
        Self::launch_root(pow_bits, with_admin, delays, RELEASE_ROOT_ZERO)
    }

    fn launch_root(pow_bits: u8, with_admin: bool, delays: &str, release_root: [u8; 32]) -> Self {
        let admin = std::env::var("QXP_TEST_POSTGRES_URL")
            .expect("QXP_TEST_POSTGRES_URL is not set: this test needs a real PostgreSQL server");
        let bin = qxp_bin();
        let tag = format!("{:x}", std::process::id() ^ u32::from(free_port()));
        let dir = std::env::temp_dir().join(format!("qxp-ffi-server-{tag}"));
        std::fs::create_dir_all(&dir).unwrap();
        let database = format!("qxp_ffi_{tag}");
        let prefix = format!("ffi_{tag}");
        let keys = dir.join("keys");
        let pinned = run(Command::new(&bin).args(["keygen", "--key-dir"]).arg(&keys));
        let pinned: serde_json::Value = serde_json::from_str(&pinned).unwrap();
        run(Command::new(&bin)
            .args(["db-init", "--admin-url", &admin, "--database", &database, "--role-prefix", &prefix, "--password-dir"])
            .arg(&dir));
        let (scheme, rest) = admin.split_once("://").unwrap();
        let host = rest.rsplit_once('@').map_or(rest, |(_, h)| h).rsplit_once('/').unwrap().0.to_owned();
        let url = |plane: &str| {
            let pw = std::fs::read_to_string(dir.join(format!("pg_{plane}"))).unwrap();
            format!("{scheme}://{prefix}_{plane}:{}@{host}/{database}", pw.trim())
        };
        let (port, vitrine_port, native_port) = (free_port(), free_port(), free_port());
        let udp_port = std::net::UdpSocket::bind("127.0.0.1:0").unwrap().local_addr().unwrap().port();
        let turn_secret = dir.join("turn_secret");
        std::fs::write(&turn_secret, [0x5e; 32]).unwrap();
        let operator = with_admin.then(|| {
            let file = dir.join("admin.key");
            let public = run(Command::new(&bin).args(["admin", "keygen", "--key-file"]).arg(&file));
            (format!("http://127.0.0.1:{}", free_port()), file, public.trim().to_owned())
        });
        let admin_keys = operator.as_ref().map_or(String::new(), |(_, _, public)| format!("admin_keys = [\"{public}\"]\n"));
        let planes = dir.join("planes.toml");
        use base64::Engine as _;
        let release_root_b64 = base64::engine::general_purpose::STANDARD.encode(release_root);
        let release_dir = dir.join("releases");
        std::fs::create_dir_all(&release_dir).unwrap();
        std::fs::write(
            &planes,
            format!(
                "key_dir = \"{}\"\nvitrine_url = \"http://127.0.0.1:{vitrine_port}\"\n\
                 issuer = \"guichet.ffi.invalid\"\norigin = \"poste.ffi.invalid\"\nfeed_id = 1\n\
                 vitrine_log_key = \"{}\"\nguichet_db = \"{}\"\nposte_db = \"{}\"\nvitrine_db = \"{}\"\n\
                 registration_pow_bits = {pow_bits}\nregistrations_per_hour = 6000\n\
                 app_release_root = \"{}\"\napp_release_dir = \"{}\"\n{admin_keys}\
                 [media]\nudp_listen = \"127.0.0.1:{udp_port}\"\nnative_listen = \"127.0.0.1:{native_port}\"\n\
                 public_addr = \"127.0.0.1:{udp_port}\"\nturn_urls = [\"turn:127.0.0.1:3478?transport=udp\"]\n\
                 turn_secret_file = \"{}\"\n",
                keys.display(),
                pinned["logKey"].as_str().unwrap(),
                url("guichet"),
                url("poste"),
                url("vitrine"),
                release_root_b64,
                release_dir.display(),
                turn_secret.display(),
            ),
        )
        .unwrap();
        let mut serve = Command::new(&bin);
        serve
            .args(["serve", "--config"])
            .arg(&planes)
            .args(["--listen", &format!("127.0.0.1:{port}"), "--vitrine-listen", &format!("127.0.0.1:{vitrine_port}")]);
        if let Some((url, _, _)) = &operator {
            serve.args(["--admin-listen", url.trim_start_matches("http://")]);
        }
        let process = serve
            .stdout(Stdio::null())
            .stderr(Stdio::null())
            .spawn()
            .unwrap();
        let mut server = Self {
            process,
            dir,
            admin,
            database,
            prefix,
            signed_config: Vec::new(),
            native_port,
            release_dir,
            planes: planes.clone(),
            bin: bin.clone(),
            operator: operator.map(|(url, file, _)| (url, file)),
        };
        // Key loading and migrations take tens of seconds in a debug build.
        let started = Instant::now();
        while !(healthy(port, "/v2/guichet/healthz") && healthy(vitrine_port, "/v2/vitrine/healthz")) {
            assert!(server.process.try_wait().unwrap().is_none(), "qxp serve exited");
            assert!(started.elapsed() < DEADLINE, "qxp serve did not start");
            std::thread::sleep(Duration::from_millis(200));
        }
        let client_json = run(Command::new(&bin)
            .args(["client-config", "--config"])
            .arg(&planes)
            .args(["--ws-base", &format!("ws://127.0.0.1:{port}"), "--vitrine-base", &format!("http://127.0.0.1:{port}")]));
        let client_path = server.dir.join("client.json");
        // Edited as text: a JSON round trip would round the u64 fields past 2^53.
        // A linked device joins the chats and gets the history within 0 to
        // 2 s instead of up to 6 hours and 10 minutes; still random.
        assert!(client_json.trim_start().starts_with('{') && !client_json.contains("\"householdAddDelayMs\"") && !client_json.contains("\"historyDelayMs\""));
        let client_json = client_json.replacen('{', "{\"householdAddDelayMs\":[0,2000],\"historyDelayMs\":[0,2000],", 1);
        for name in delays.split('"').filter(|part| part.ends_with("Ms")) {
            assert!(!client_json.contains(name), "{name} is already set");
        }
        let client_json = client_json.replacen('{', &format!("{{{delays}"), 1);
        std::fs::write(&client_path, client_json).unwrap();
        let signed_path = server.dir.join("config.qxcf");
        run(Command::new(&bin)
            .args(["sign-config", "--config"])
            .arg(&planes)
            .arg("--client-config")
            .arg(&client_path)
            .args(["--seq", "1", "--out"])
            .arg(&signed_path));
        server.signed_config = std::fs::read(signed_path).unwrap();
        server
    }
}

impl Drop for Server {
    fn drop(&mut self) {
        if let Err(e) = self.process.kill().and_then(|()| self.process.wait().map(drop)) {
            eprintln!("qxp serve: {e}");
        }
        let mut psql = Command::new("psql");
        psql.arg(&self.admin)
            .arg("-q")
            .args(["-c", &format!("DROP DATABASE IF EXISTS {} WITH (FORCE)", self.database)]);
        for plane in ["guichet", "poste", "vitrine"] {
            psql.args(["-c", &format!("DROP ROLE IF EXISTS {}_{plane}", self.prefix)]);
        }
        if !psql.status().is_ok_and(|s| s.success()) {
            eprintln!("cleanup: drop {} and the {}_* roles by hand", self.database, self.prefix);
        }
        if let Err(e) = std::fs::remove_dir_all(&self.dir) {
            eprintln!("cleanup {}: {e}", self.dir.display());
        }
    }
}

fn healthy(port: u16, path: &str) -> bool {
    use std::io::{Read, Write};
    let Ok(mut stream) = std::net::TcpStream::connect(("127.0.0.1", port)) else {
        return false;
    };
    if write!(stream, "GET {path} HTTP/1.1\r\nHost: 127.0.0.1\r\nConnection: close\r\n\r\n").is_err() {
        return false;
    }
    let mut response = String::new();
    stream.read_to_string(&mut response).is_ok() && response.starts_with("HTTP/1.1 200")
}
