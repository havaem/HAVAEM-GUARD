<div align="center">

<img src="docs/icon.svg" width="112" alt="Biểu tượng HAVAEMGuard" />

# HAVAEMGuard

**Giữ thông báo đẩy (FCM) và Gmail hoạt động trên HyperOS 3 / 4 ROM Trung Quốc, kể cả khi máy ngủ.**

Dành cho Xiaomi, Redmi và POCO. Không cần root, Shizuku hay ADB.

[![Build APK](https://github.com/havaem/HAVAEM-GUARD/actions/workflows/build-apk.yml/badge.svg?branch=main)](https://github.com/havaem/HAVAEM-GUARD/actions/workflows/build-apk.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

[Tải APK](https://github.com/havaem/HAVAEM-GUARD/releases/latest) · [Cài đặt](#cài-đặt) · [Giới hạn](#giới-hạn) · [Build](#build)

</div>

## Tính năng

- **Chống đóng băng:** giữ Google Play services trong các danh sách miễn hạn chế của HyperOS và thêm lại khi bị xóa.
- **Bảo vệ khi ngủ:** duy trì cả trong khung 23:00–07:59, khi HyperOS 4 siết chặt hơn.
- **Tự kết nối lại FCM:** khoảng 15 phút một lần khi ngủ, khi mở khóa và sau khi đổi mạng.
- **Gmail dự phòng:** định kỳ yêu cầu Gmail đồng bộ và chỉ ra cài đặt còn thiếu.

## Cài đặt

1. Tải và cài APK từ [Releases](https://github.com/havaem/HAVAEM-GUARD/releases/latest).
2. Mở ứng dụng, cấp quyền **Sửa đổi cài đặt hệ thống**, rồi nhấn **Bật bảo vệ**.
3. Bật **Tự khởi chạy** và đặt pin **Không hạn chế** cho HAVAEMGuard và từng ứng dụng cần nhận thông báo.
4. Nếu dùng Gmail, mở mục **Gmail** và sửa các mục màu đỏ.

Nếu máy báo ứng dụng dành cho Android quá cũ, cài từ máy tính:

```sh
adb install --bypass-low-target-sdk-block HAVAEMGuard.apk
```

> [!IMPORTANT]
> Trước khi gỡ ứng dụng, hãy tắt **Bảo vệ khi ngủ** để xóa các mục đã thêm vào hệ thống.

## Giới hạn

- Không đọc được trạng thái kết nối FCM. Xem bằng **Chi tiết và công cụ → Mở chẩn đoán FCM**.
- Khi máy ngủ sâu, việc kết nối lại và đồng bộ Gmail có thể đến muộn.
- **Chế độ ngủ** của HyperOS có thể tắt mạng hoàn toàn. Hãy tắt chế độ này nếu cần thông báo ban đêm.
- Không hỗ trợ Không gian thứ hai và ứng dụng nhân bản.
- Dựa trên cơ chế Xiaomi không công bố, nên có thể ngừng hoạt động sau bản cập nhật HyperOS.

## Build

Yêu cầu JDK 17 và Android SDK 35.

```sh
./gradlew :app:testReleaseUnitTest :app:assembleDebug
```

<details>
<summary>Ký và phát hành</summary>

<br>

Để ký bản release (`:app:assembleRelease`), đặt các biến môi trường:

| Cục bộ | GitHub Secrets |
|---|---|
| `HAVAEMGUARD_KEYSTORE_FILE` | `SIGNING_KEYSTORE_BASE64` |
| `HAVAEMGUARD_KEYSTORE_PASSWORD` | `SIGNING_KEYSTORE_PASSWORD` |
| `HAVAEMGUARD_KEY_ALIAS` | `SIGNING_KEY_ALIAS` |
| `HAVAEMGUARD_KEY_PASSWORD` | `SIGNING_KEY_PASSWORD` (bỏ trống nếu trùng mật khẩu keystore) |

Mỗi lần push lên `main`, trừ khi chỉ sửa file `.md`, GitHub Actions tự đăng bản mới lên Releases.

</details>

> [!WARNING]
> Không nâng `targetSdk 22`. Android chỉ cho ứng dụng nhắm tới SDK 22 trở xuống ghi vào các danh sách riêng của Xiaomi.

## Tham khảo

Cơ chế của HyperOS được cộng đồng điều tra tại [hyperos-fcm-fix](https://github.com/dingwen07/hyperos-fcm-fix/blob/main/docs/xiaomi-hyperos4-nighttime-fcm-investigation.md), [Suzumori](https://github.com/27161433/Suzumori) và [hyperos-cn-notification-fix](https://github.com/Le0n1Dos/hyperos-cn-notification-fix/blob/main/docs/RESEARCH.md).

## Giấy phép

[MIT](LICENSE)
