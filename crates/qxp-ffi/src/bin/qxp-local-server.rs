//! Starts a throwaway `qxp serve` on 127.0.0.1 for the app's JVM tests:
//! writes its signed client configuration to the path given as the first
//! argument, prints `ready`, and stops the server and drops its database
//! once standard input closes. The optional second argument is the
//! registration proof-of-work difficulty (default 0).

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::io::Read;

#[path = "../../tests/support/server.rs"]
mod server;

fn main() {
    let mut args = std::env::args().skip(1);
    let out = args.next().expect("usage: qxp-local-server <config-out> [pow-bits]");
    let pow_bits = args.next().map_or(0, |b| b.parse().expect("pow bits"));
    let server = server::Server::start(pow_bits);
    std::fs::write(&out, &server.signed_config).unwrap();
    println!("ready");
    let mut sink = Vec::new();
    // Any outcome, EOF or error, means the test is gone.
    let _closed = std::io::stdin().read_to_end(&mut sink);
    drop(server);
}
