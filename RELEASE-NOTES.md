# GRAPE2TV 1.4.2

Tiếng Việt · [English](#english)

## Có gì mới

- **Bật Now Playing ngay trong app trên TV không có màn hình "Truy cập thông báo"** (ví dụ Sony Bravia đời cũ): chạy một lần `adb shell pm grant com.grape2tv.home android.permission.WRITE_SECURE_SETTINGS`, sau đó bấm dòng Now Playing trong Cài đặt, app tự cấp quyền thông báo và bật tính năng.
- Khi chưa có quyền, app thử mở màn hình quyền thông báo của Cài đặt theo nhiều cách trước khi hiện hướng dẫn.

## Nâng cấp

- Phiên bản `1.4.2`, `versionCode` 19.
- Ký bằng cùng keystore với bản cũ để cài đè được.

---

## English

## What's new

- **Turn on Now Playing from inside the app on TVs with no "Notification access" screen** (for example older Sony Bravia): run `adb shell pm grant com.grape2tv.home android.permission.WRITE_SECURE_SETTINGS` once, then press the Now Playing row in Settings; the app grants itself notification access and switches the feature on.
- Without that permission, the app tries several ways to open the system's notification-access screen before showing the instructions.

## Upgrade

- Version `1.4.2`, `versionCode` 19.
- Signed with the same keystore as earlier releases, so it installs over them.
