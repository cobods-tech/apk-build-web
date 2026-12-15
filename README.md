# GL-web 4.9

Independent GL-web project migrated from the GL 4.9 code line.

- Project directory: [GL-web](./GL-web)
- Application ID: `com.cobods.glweb`
- Version: `4.9`
- Build workflow: [GL-web 4.9 APK](./.github/workflows/gl-web.yml)

The full GL application source is kept in this repository, separately from `cobods-tech/apk-build`. The original repository is not modified.

**Runtime note:** the current “web” interface is HTML/JavaScript hosted in an Android WebView. Some operations rely on Android's `GLNative` bridge for encrypted storage, browser/session handling, clipboard, QR scanning, and native account functions. The project source is migrated and renamed GL-web; a fully standalone browser deployment still needs browser-side adapters for those native services.

Signing keys and private signing archives are intentionally not included in this public repository. CI uses the default debug signing key.
