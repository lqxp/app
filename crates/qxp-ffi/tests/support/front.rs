//! A local stand-in for the production media front: TLS 1.3 with the
//! hybrid group, routed by ALPN to the relay's native listener.

use std::net::TcpListener;

/// The production front in small: TLS 1.3 with the hybrid group only, ALPN
/// `qxp-media/1` only, and the stream passed in clear to the relay. Returns
/// its port and certificate.
#[allow(dead_code, reason = "only the native media tests use it")]
pub fn media_front(native_port: u16) -> (u16, Vec<u8>) {
    use std::sync::Arc;

    let certified = rcgen::generate_simple_self_signed(vec!["localhost".to_owned()]).unwrap();
    let der = certified.cert.der().to_vec();
    let key = rustls::pki_types::PrivateKeyDer::Pkcs8(certified.signing_key.serialize_der().into());
    let mut provider = rustls::crypto::aws_lc_rs::default_provider();
    provider.kx_groups = vec![rustls::crypto::aws_lc_rs::kx_group::X25519MLKEM768];
    let mut config = rustls::ServerConfig::builder_with_provider(Arc::new(provider))
        .with_protocol_versions(&[&rustls::version::TLS13])
        .unwrap()
        .with_no_client_auth()
        .with_single_cert(vec![der.clone().into()], key)
        .unwrap();
    config.alpn_protocols = vec![b"qxp-media/1".to_vec()];
    let acceptor = tokio_rustls::TlsAcceptor::from(Arc::new(config));
    let listener = TcpListener::bind("127.0.0.1:0").unwrap();
    listener.set_nonblocking(true).unwrap();
    let port = listener.local_addr().unwrap().port();
    std::thread::spawn(move || {
        let runtime = tokio::runtime::Builder::new_current_thread().enable_all().build().unwrap();
        runtime.block_on(async move {
            let listener = tokio::net::TcpListener::from_std(listener).unwrap();
            while let Ok((tcp, _)) = listener.accept().await {
                let acceptor = acceptor.clone();
                tokio::spawn(async move {
                    let Ok(mut tls) = acceptor.accept(tcp).await else { return };
                    assert_eq!(tls.get_ref().1.alpn_protocol(), Some(&b"qxp-media/1"[..]));
                    let mut relay = tokio::net::TcpStream::connect(("127.0.0.1", native_port)).await.unwrap();
                    let _ended = tokio::io::copy_bidirectional(&mut tls, &mut relay).await;
                });
            }
        });
    });
    (port, der)
}
