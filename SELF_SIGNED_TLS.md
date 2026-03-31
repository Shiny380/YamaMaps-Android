# Self-Signed TLS Setup

The Android app now trusts the bundled certificate at `app/src/main/res/raw/dev_server_cert.pem`
via `app/src/main/res/xml/network_security_config.xml`.

Use the files like this:

- Android app trust store: copy the public certificate into `app/src/main/res/raw/dev_server_cert.pem`
- Server TLS certificate: the server must present the matching certificate during the TLS handshake
- Server private key: keep it on the server only; do not put it in the app

Set `serverUrl` in `local.properties` to an HTTPS URL, for example:

```properties
serverUrl=https://10.0.2.2:8080
```

Important:

- The host in `serverUrl` must match the certificate SAN/CN. If the cert was issued for `localhost`, using `https://10.0.2.2:8080` will still fail hostname verification.
- If you use `adb reverse` or this repo's `reverse-tcp.sh`, then `https://127.0.0.1:8080` or `https://localhost:8080` only works if the certificate was generated for that exact host.
- The app does not need any custom OkHttp SSL code for this setup; all existing `OkHttpClient` instances use Android's trust config.
