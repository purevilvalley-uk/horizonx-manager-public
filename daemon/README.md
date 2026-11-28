# Patched PHH Superuser daemon source

This directory carries the source for the `phh-su` / `su` binary embedded in the
Horizon X A16 images. It is included in the public mirror so the root stack is
auditable independently of the private fork.

## Provenance

- Upstream: https://github.com/phhusson/Superuser
- Upstream commit: `9ae9705874b9fc7d3990aac639ab9667b06519c0` (2017-04-28)
- Source snapshot: `phh-superuser/` (complete `Superuser/jni` tree plus `packageName`)
- Embedded binaries: SHA-256 `11154bd9434d6f8c155ed5e06020edd8112f8da2840d5a818e231c31fbdf7f81`
- Image paths: `/system/bin/phh-su` and `/system/bin/su`
- Socket: `/dev/hz.grayson.dev.daemon`
- Database used by the daemon: `/data/data/hz.grayson.dev/databases/su.sqlite`
- Version string in the binary: `17 hz.grayson.dev`

`horizonx-daemon.patch` is the complete diff from the upstream snapshot to the
patched source in `phh-superuser/`.

## Patches applied

1. `Superuser/packageName` changed from `me.phh.superuser` to `hz.grayson.dev`.
   Because `REQUESTOR_PREFIX` remains `com.koushikdutta.superuser`, the daemon
   requests `hz.grayson.dev/com.koushikdutta.superuser.RequestActivity` and
   `...SuReceiver`, matching the compatibility components in the manager APK.
2. All `u:r:su:s0` execution contexts changed to `u:r:phhsu_daemon:s0`.
3. The daemon's `setfscreatecon()` label changed from
   `u:object_r:su_daemon:s0` to `u:object_r:phhsu_daemon:s0`.

The binary's embedded strings were checked against this source: it contains
`17 hz.grayson.dev`, the `hz.grayson.dev/...` component names, the Horizon X
socket and database paths, `u:r:phhsu_daemon:s0`, `u:r:su_light:s0`,
`u:object_r:phhsu_daemon:s0`, and `u:object_r:system_file:s0`, with no
`me.phh.superuser` or `u:r:su:s0` remnants. No local Android NDK was available
to perform a bit-for-bit rebuild, so this repository publishes the patched
source rather than claiming a locally reproduced binary hash.

## Build shape

The upstream `Superuser/jni/Android.mk` is unchanged. It reads
`Superuser/packageName` through `-DREQUESTOR`, builds a static `su` executable
from the `su/` sources plus bundled `sqlite3`, `libselinux`, and `libsepol`, and
installs it as `/system/xbin/su` with a `/system/bin/su` symlink. The GSI patcher
installs the same binary at both `/system/bin/phh-su` and `/system/bin/su`;
`su.rc` starts `/system/bin/phh-su --daemon`.

Licensing follows the upstream project: see `phh-superuser/LICENSE` and the
per-file headers in `phh-superuser/Superuser/jni`.
