# Horizon X manager

This is a fork of the KernelSU manager application. It keeps KernelSU's Gradle
build scaffold and Compose presentation patterns, but replaces the kernel/driver
backend with the PHH Superuser backend used by the Horizon X GSI project.

- Package identity: `hz.grayson.dev`
- Display name: `Horizon X`
- Launcher: `me.weishu.kernelsu.ui.MainActivity`
- Daemon socket: `/dev/hz.grayson.dev.daemon`
- Database: `/data/data/hz.grayson.dev/databases/su.sqlite`

The manager enumerates real installed packages through `PackageManager`, shows
real icons, labels, package names and UIDs, and grants or revokes root by
writing the `uid_policy` table that the patched PHH daemon queries.

## Source availability

This development repository is private. The complete corresponding source for
the manager and the patched daemon is published in the public mirror:

`https://github.com/purevilvalley-uk/horizonx-manager-public`

The public mirror must contain the same commit that produced any distributed
APK. See `NOTICE` for license details.

## Building

The signed release APK is built by GitHub Actions (`Build Horizon X manager`).
Four repository secrets are required: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`,
`KEY_ALIAS`, `KEY_PASSWORD`. The workflow fails early if any is missing.

The build overrides version and identity:

```
./gradlew clean assembleRelease \
  -PKSU_PACKAGE_NAME=hz.grayson.dev \
  -PKSU_NAME='Horizon X' \
  -PHORIZONX_VERSION_CODE=2 \
  -PHORIZONX_VERSION_NAME=1.0.horizonx7
```

## License

Manager-derived code is GPL-3.0-or-later, inherited from KernelSU. The original
`LICENSE` is retained at the repository root. Kernel code, UAPI headers, native
JNI bridge, Rust userspace and all kernel-specific features were removed from
this fork.
