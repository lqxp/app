//! Writes a signed client configuration with fresh keys to stdout, for the
//! Kotlin tests. Only public keys go into it; the private keys are dropped.
//! It expires on day 40 000 (7 July 2079).

use std::io::Write;

use base64::engine::general_purpose::STANDARD as B64;
use base64::Engine as _;
use qxp_core::noise::StaticKeys;
use qxp_core::sig::{IdentityKey, MlDsa65Key};

const EXPIRES_DAY: u32 = 40_000;

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let log = IdentityKey::generate()?;
    let json = serde_json::to_vec(&serde_json::json!({
        "guichetUrl": "wss://qxp.invalid/guichet",
        "posteRpcUrl": "wss://qxp.invalid/poste",
        "posteFeedUrl": "wss://qxp.invalid/feed",
        "vitrineUrl": "https://qxp.invalid/vitrine",
        "guichetStatic": B64.encode(StaticKeys::generate()?.public().to_bytes()),
        "posteStatic": B64.encode(StaticKeys::generate()?.public().to_bytes()),
        "checkpointKey": B64.encode(MlDsa65Key::generate()?.public()),
        "logKey": B64.encode(log.public()),
        "issuer": "qxp.invalid",
        "origin": "https://qxp.invalid",
        "feedId": 1,
        "inviteBase": "https://qxp.invalid/#invite=",
        // The core needs at least one witness; the tests never reach one.
        "witnesses": [B64.encode(MlDsa65Key::generate()?.public())],
        "witnessThreshold": 1,
    }))?;
    let signed = qxp_core::signedconfig::sign(&log, 1, EXPIRES_DAY, &json)?;
    std::io::stdout().write_all(&signed)?;
    Ok(())
}
