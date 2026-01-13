This project is an android mapping app.
It uses Jetpack Compose.
Key libraries are:

- Ramani Maps https://github.com/ramani-maps/ramani-maps
    - A Compose wrapper library around the Android native Maplibre library
        - https://github.com/maplibre/maplibre-native
        - https://maplibre.org/maplibre-native/android/api/

I have a custom backend for serving tiles which is protected with OIDC to get a JWT for auth
