//! The self view choice of calls through the bindings against a
//! real `qxp serve`: shown in the bottom end corner until changed, the
//! change survives a restart, and the default leaves nothing behind.
//! Needs PostgreSQL (`QXP_TEST_POSTGRES_URL`) and the `qxp` binary
//! (`QXP_BIN`, or the one built next to this test).

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use futures::executor::block_on;
use qxp_ffi::{CallSelfView, Network, QxpClient, SelfViewCorner};

mod support;
use support::server::Server;

#[test]
fn the_self_view_choice_survives_a_restart() {
    let server = Server::start(0);
    block_on(async {
        let open = |state| QxpClient::from_signed_config(server.signed_config.clone(), state, Network::Direct);
        let alice = open(None).await.unwrap();
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();

        let shown = CallSelfView { hidden: false, corner: SelfViewCorner::BottomEnd };
        assert_eq!(alice.call_self_view().await.unwrap(), shown);
        let moved = CallSelfView { hidden: true, corner: SelfViewCorner::TopStart };
        assert_eq!(alice.set_call_self_view(moved).await.unwrap(), moved);

        let state = alice.export_state().await.unwrap();
        drop(alice);
        let alice = open(Some(state)).await.unwrap();
        assert_eq!(alice.call_self_view().await.unwrap(), moved);

        assert_eq!(alice.set_call_self_view(shown).await.unwrap(), shown);
        let state = alice.export_state().await.unwrap();
        drop(alice);
        let alice = open(Some(state)).await.unwrap();
        assert_eq!(alice.call_self_view().await.unwrap(), shown);
    });
}
