<div align="center">

**Tiếng Việt** · [English](README.en.md)

<img src="docs/hero.png" alt="HAVAEMGuard: giữ thông báo đẩy hoạt động trên HyperOS, kể cả khi máy ngủ" />

<br><br>

[![Phiên bản](https://img.shields.io/github/v/release/havaem/HAVAEM-GUARD?label=phi%C3%AAn%20b%E1%BA%A3n&color=0B57D0)](https://github.com/havaem/HAVAEM-GUARD/releases/latest)
[![Build APK](https://github.com/havaem/HAVAEM-GUARD/actions/workflows/build-apk.yml/badge.svg?branch=main)](https://github.com/havaem/HAVAEM-GUARD/actions/workflows/build-apk.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-16244A.svg)](LICENSE)

### [Tải APK mới nhất](https://github.com/havaem/HAVAEM-GUARD/releases/latest)

Dành cho Xiaomi, Redmi và POCO chạy HyperOS 3 / 4 ROM Trung Quốc.<br>
Không cần root hay Shizuku.

</div>

## Vì sao cần HAVAEMGuard?

Để tiết kiệm pin, HyperOS ROM Trung Quốc đóng băng Google Play services khi tắt màn hình. Thông báo đẩy (FCM) vì thế đến trễ hoặc mất hẳn. HAVAEMGuard giữ Google Play services được miễn hạn chế và chủ động nối lại FCM.

## Tính năng

| | |
|---|---|
| **Chống đóng băng** | Giữ Google Play services và những ứng dụng bạn chọn trong danh sách miễn hạn chế, tự thêm lại khi HyperOS xóa. |
| **Bảo vệ khi ngủ** | Vẫn hoạt động từ 23:00 đến 07:59, khi HyperOS 4 siết chặt hơn. |
| **Tự nối lại FCM** | Theo nhịp bạn chọn (5 phút đến 12 giờ), khi mở khóa và sau khi đổi mạng. Tắt được từng trường hợp. |
| **Thông báo tùy biến** | Đổi tiêu đề, nội dung, biểu tượng, màu; chèn giờ kiểm tra và số lần sửa; thêm nút kết nối lại, chẩn đoán, tắt bảo vệ. |
| **Giao diện tùy biến** | 10 chủ đề, có chủ đề theo màu hình nền (Android 12 trở lên), nền đen tuyệt đối và cỡ chữ riêng. |
| **Cập nhật trong app** | Tự kiểm tra bản mới khi mở app, tải từ GitHub Releases và cài sau khi bạn xác nhận. Có kênh nightly cho ai muốn thử sớm. |
| **Hướng dẫn xử lý** | Mục **Vẫn mất thông báo?** mở đúng cài đặt cần sửa. |

## Màn hình

<table>
<tr>
<td align="center" width="33%"><img src="docs/screen-home.png" alt="Trang chính báo Đang bảo vệ" /></td>
<td align="center" width="33%"><img src="docs/screen-interval.png" alt="Chọn nhịp kiểm tra 15 phút, 30 phút hoặc 1 giờ" /></td>
<td align="center" width="33%"><img src="docs/screen-notif.png" alt="Trang tùy chỉnh thông báo thường trực" /></td>
</tr>
<tr>
<td align="center"><b>Trạng thái trong một cái nhìn</b></td>
<td align="center"><b>Chọn nhịp hợp với pin</b></td>
<td align="center"><b>Thông báo theo ý bạn</b></td>
</tr>
</table>

### 10 chủ đề màu, sáng và tối

<img src="docs/themes.png" alt="Năm trong số mười chủ đề màu của HAVAEMGuard" />

## Cài đặt

1. Tải và cài APK từ [bản mới nhất](https://github.com/havaem/HAVAEM-GUARD/releases/latest).
2. Mở ứng dụng và làm theo trang **Thiết lập nhanh**.
3. Bật **Tự khởi chạy** và đặt pin **Không hạn chế** cho các ứng dụng cần nhận thông báo.

App theo ngôn ngữ của máy: máy tiếng Việt dùng tiếng Việt, còn lại dùng tiếng Anh. Có thể đổi trong app.

<details>
<summary>Máy báo ứng dụng dành cho Android quá cũ?</summary>

<br>

Cài từ máy tính bằng ADB:

```sh
adb install --bypass-low-target-sdk-block HAVAEMGuard-v1.0.N.apk
```

</details>

> [!IMPORTANT]
> Trước khi gỡ ứng dụng, hãy tắt **Bảo vệ khi ngủ** để xóa các mục đã thêm vào hệ thống.

## Giới hạn

- Không đọc được trạng thái kết nối FCM. Xem bằng **Vẫn mất thông báo? → Mở chẩn đoán FCM**.
- Không sửa được khi HyperOS chặn mạng của Google Play services hoặc **Chế độ ngủ** tắt mạng. Hãy làm theo mục **Vẫn mất thông báo?**.
- Nếu máy từ chối cài bản cập nhật vì "không tương thích", hãy cài bằng ADB như ở trên.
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

Phát triển trên nhánh `dev`. GitHub Actions tự build, ký và phát hành:

| Thao tác | Kết quả |
|---|---|
| Push lên `dev` | Build và chạy test, không phát hành |
| Push tag `nightly-*` | Bản nightly (pre-release) |
| Merge `dev` vào `main` | Gắn tag `v1.0.N` và phát hành bản ổn định |

```sh
# Cài lệnh tắt một lần, sau đó gõ "git nightly" để ra bản nightly từ dev
git config alias.nightly '!t=nightly-$(date +%Y%m%d-%H%M) && git tag "$t" dev && git push origin dev "$t"'
```

Chỉ sửa file `.md` hoặc `docs/` thì không build.

</details>

> [!WARNING]
> Không nâng `targetSdk 22`. Android chỉ cho ứng dụng nhắm tới SDK 22 trở xuống ghi vào các danh sách riêng của Xiaomi.

## Ghi nhận

Cơ chế của HyperOS được cộng đồng điều tra tại [hyperos-fcm-fix](https://github.com/dingwen07/hyperos-fcm-fix), [Suzumori](https://github.com/27161433/Suzumori) và [hyperos-cn-notification-fix](https://github.com/Le0n1Dos/hyperos-cn-notification-fix).

Phát hành theo giấy phép [MIT](LICENSE).

<sub>Mã nguồn được phát triển từ [ReedGAOOO/FCMGuard-HyperOS](https://github.com/ReedGAOOO/FCMGuard-HyperOS).</sub>
