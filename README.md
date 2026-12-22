# OtoTube (OledPro X4)

Ứng dụng phát YouTube mã nguồn mở sạch, tối ưu cho màn hình Android ô tô **OledPro X4** (Android 10, chip 7862, 1280×720 ngang).

## Tính năng chính
- **Giao diện ngang 1280×720 tối giản**: Nền tối chống chói ban đêm, nút bấm to dễ thao tác khi lái xe.
- **Phát nền & điều khiển vô-lăng**: Sử dụng `AndroidX Media3` (`MediaSessionService` + `MediaButtonReceiver`) ăn phím Next / Prev / Play-Pause.
- **Tìm kiếm giọng nói tiếng Việt**: Hỗ trợ `SpeechRecognizer` (`vi-VN`).
- **Tối ưu RAM 3GB & mạng 4G yếu**: Mặc định chọn luồng `720p` muxed nhẹ máy, cho phép chuyển nhanh `720p / 480p / 360p` và tự hạ chất lượng khi mạng giật.
- **Lịch sử xem cục bộ**: Lưu trực tiếp trên màn hình xe, không cần đăng nhập hay thu phí bản quyền.

## Cách tự build file `.apk` miễn phí (không cần cài Android Studio)
1. Giải nén file `OtoTube-OledProX4.zip`.
2. Tạo một kho (repository) mới trên **GitHub** (có thể để Private hoặc Public).
3. Tải toàn bộ file trong thư mục `OtoTube/` lên GitHub (bao gồm cả thư mục ẩn `.github/workflows/build-apk.yml`).
4. Vào tab **Actions** trên GitHub → chọn workflow **Build OtoTube APK** (sẽ tự chạy khi bạn push code, hoặc bấm **Run workflow**).
5. Chờ khoảng 3–5 phút → vào lần chạy vừa xong → mục **Artifacts** → tải **`OtoTube-OledProX4-debug`** về giải nén lấy file `app-debug.apk`.
6. Chép `app-debug.apk` vào USB, cắm vào **OledPro X4** và mở trình quản lý file để cài đặt.
   *(Nếu dùng Android 10 lần đầu cài APK ngoài, bật mục "Cho phép từ nguồn này").*

## Mở bằng Android Studio (nếu muốn tự tùy chỉnh)
- Mở trực tiếp thư mục `OtoTube/` bằng Android Studio (JDK 17).
- Chờ Gradle sync xong → chọn **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
