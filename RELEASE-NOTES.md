# GRAPE2TV 1.4.4

Tiếng Việt · [English](#english)

## Có gì mới

- **Kiểm soát của phụ huynh** (Cài đặt → Hệ thống): đặt PIN, số phút xem mỗi ngày dùng chung cho các app bạn chọn (YouTube được chọn sẵn) và khung giờ được xem. TV báo trước 5 phút, hết giờ thì khóa; nhập PIN để thêm 15, 30 hoặc 60 phút.
- **Hỏi PIN khi vào Cài đặt TV hoặc gỡ app.**
- **Chống gỡ GRAPE2TV:** bật trong Kiểm soát của phụ huynh để app không bị gỡ.
- **Sửa lịch:** khi máy không dùng tiếng Việt, hàng thứ trong tuần hiện đúng 7 ngày.

## Cần cấp quyền một lần

```
adb shell pm grant com.grape2tv.home android.permission.WRITE_SECURE_SETTINGS
```

Nếu TV không có màn hình cấp quyền cho mục "Chống gỡ", chạy thêm:

```
adb shell dpm set-active-admin com.grape2tv.home/com.gathin.tvhome.ParentalAdmin
```

## Lưu ý

- Tính năng kiểm soát mới được thử trên máy ảo, chưa thử trên TV thật. Hãy tự thử trên TV trước khi dùng.
- Khôi phục cài đặt gốc hoặc chế độ an toàn vẫn vượt qua được kiểm soát.

## Nâng cấp

- Phiên bản `1.4.4`, `versionCode` 21.
- Ký bằng cùng keystore với bản cũ để cài đè được.

---

## English

## What's new

- **Parental control** (Settings → System): a PIN, a daily number of minutes shared by the apps you pick (YouTube is preselected) and allowed hours. The TV warns 5 minutes ahead and locks when the time is up; the PIN adds 15, 30 or 60 minutes.
- **PIN for the TV's settings and for removing apps.**
- **Block uninstalling GRAPE2TV:** switch it on in Parental control so the app cannot be removed.
- **Calendar fix:** in languages other than Vietnamese the weekday row shows all seven days correctly.

## Permission needed once

```
adb shell pm grant com.grape2tv.home android.permission.WRITE_SECURE_SETTINGS
```

If the TV has no screen to allow "Block uninstalling", also run:

```
adb shell dpm set-active-admin com.grape2tv.home/com.gathin.tvhome.ParentalAdmin
```

## Note

- Parental control has been tested on an emulator only, not on a real TV. Try it on your TV before relying on it.
- A factory reset or safe mode still gets around it.

## Upgrade

- Version `1.4.4`, `versionCode` 21.
- Signed with the same keystore as earlier releases, so it installs over them.
