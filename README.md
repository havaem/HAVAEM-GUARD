<p align="center">
  <img src="docs/icon.svg" width="160" alt="Biểu tượng HAVAEMGuard" />
</p>

# HAVAEMGuard

Giữ Google Play services và thông báo đẩy (FCM) hoạt động trên máy Xiaomi / Redmi / POCO dùng **HyperOS 3 hoặc HyperOS 4 ROM Trung Quốc**, kể cả khi điện thoại ngủ. Không cần root, Shizuku hay ADB. Bản dùng cá nhân.

## Cài đặt

1. Cài APK. Nếu máy báo ứng dụng dành cho Android quá cũ, cài từ máy tính: `adb install --bypass-low-target-sdk-block app-release.apk`.
2. Lần mở đầu, HyperOS hiện danh sách quyền. Giữ **Sửa đổi cài đặt hệ thống** (bắt buộc) và **quyền xem danh sách ứng dụng** (chỉ dùng khi quét ứng dụng FCM). Các quyền khác có thể tắt.
3. Nhấn **Bảo vệ ngay**, rồi bật **Bảo vệ tự động**.
4. Bật **Tự khởi chạy** cho HAVAEMGuard và đặt pin thành **Không hạn chế**. Nhấn vào ô màu đỏ trong ứng dụng để mở đúng phần cài đặt.
5. Mở **Kiểm tra Gmail**, sửa các ô màu đỏ, rồi bật âm thanh, rung và màn hình khóa trong **Thông báo Gmail**.
6. Giữ **Thông báo thường trực** và **Bảo vệ khi ngủ** bật.
7. Với từng ứng dụng cần nhận thông báo, cũng bật **Tự khởi chạy** và đặt pin **Không hạn chế**.

**Trước khi gỡ ứng dụng**, tắt **Bảo vệ khi ngủ** để xóa các mục đã thêm vào hệ thống.

## Vì sao HyperOS làm mất thông báo, và ứng dụng xử lý thế nào

| Nguyên nhân | Cách xử lý |
|---|---|
| Khi tắt màn hình, HyperOS đóng băng Google Play services nếu nó không có trong `MILLET_NO_RESTRICT_APP`. PowerKeeper thường ghi đè danh sách này. | Theo dõi danh sách và thêm lại ngay |
| Từ 23:00 đến 07:59, khi máy ngủ sâu, HyperOS 4 bỏ qua danh sách trên. | Thêm Google Play services và HAVAEMGuard vào `com.miui.game.allowlist`, danh sách không bị giới hạn giờ |
| Sau khi khởi động lại, hệ thống không tự nạp `com.miui.game.allowlist`. | Đổi dấu `_` ở cuối một lần sau mỗi lần khởi động để hệ thống nạp lại |
| Thêm vào danh sách không giải phóng tiến trình đã bị đóng băng. | Gửi yêu cầu giải phóng, đợi 1,5 giây rồi yêu cầu FCM kết nối lại |
| Gmail vẫn có thể lỡ thông báo dù FCM đã được bảo vệ. | Nhờ Gmail tự đồng bộ, cách nhau ít nhất 30 phút khi chạy nền và 10 phút khi mở khóa. Mục **Kiểm tra Gmail** chỉ ra cài đặt còn thiếu |
| HyperOS 4 có thể hoãn báo thức tự kết nối lại của Google Play services. | Tự yêu cầu kết nối lại khoảng 15 phút một lần khi ngủ, khi mở khóa và 20 giây sau khi đổi mạng |

Các cơ chế của HyperOS ở trên lấy từ kết quả điều tra của cộng đồng: [hyperos-fcm-fix](https://github.com/dingwen07/hyperos-fcm-fix/blob/main/docs/xiaomi-hyperos4-nighttime-fcm-investigation.md), [Suzumori](https://github.com/27161433/Suzumori) và [hyperos-cn-notification-fix](https://github.com/Le0n1Dos/hyperos-cn-notification-fix/blob/main/docs/RESEARCH.md). Xiaomi không công bố tài liệu về chúng và có thể thay đổi trong bản cập nhật.

## Giới hạn

- Ứng dụng không đọc được trạng thái kết nối FCM. Dùng **Mở chẩn đoán FCM** để xem.
- Khi máy ngủ sâu, Android có thể hoãn đồng bộ Gmail dự phòng.
- Không bảo vệ Không gian thứ hai hoặc ứng dụng nhân bản.
- **Chế độ ngủ** của HyperOS có thể tắt mạng hoàn toàn. Hãy tắt chế độ đó nếu cần nhận thông báo ban đêm.
- Báo thức 15 phút có thể đến muộn hơn khi máy ngủ sâu.

## Build

Cần JDK 17 và Android SDK 35.

```sh
./gradlew :app:testReleaseUnitTest :app:assembleRelease
```

Để ký APK, đặt các biến môi trường `HAVAEMGUARD_KEYSTORE_FILE`, `HAVAEMGUARD_KEYSTORE_PASSWORD`, `HAVAEMGUARD_KEY_ALIAS` và `HAVAEMGUARD_KEY_PASSWORD`. Khi không có, bản release sẽ không được ký; dùng `:app:assembleDebug` để có APK cài được ngay.

Mỗi lần push lên `main` (trừ khi chỉ sửa file `.md`), GitHub Actions build APK, tăng phiên bản và đăng lên **Releases**. Việc này cần ba Secrets: `SIGNING_KEYSTORE_BASE64`, `SIGNING_KEYSTORE_PASSWORD` và `SIGNING_KEY_ALIAS`. Khi thiếu, APK chỉ được ký bằng khóa tạm và lưu trong Actions.

Không nâng `targetSdk 22`: Android chỉ cho ứng dụng nhắm tới SDK 22 trở xuống ghi vào các danh sách riêng của Xiaomi.

## Giấy phép

[MIT](LICENSE)
