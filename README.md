# BienSoXe - Ứng dụng nhận dạng biển số xe (Android)

Ứng dụng Android chụp hoặc chọn ảnh biển số, nhận dạng ký tự bằng ML Kit,
phân loại xe máy/ô tô và đối chiếu với danh sách biển số đã lưu.

## Tính năng
- Chụp ảnh bằng camera hoặc chọn ảnh từ thư viện
- Nhận dạng biển số bằng ML Kit Text Recognition (chạy offline trên thiết bị)
- Hậu xử lý kết quả OCR: sửa các ký tự dễ nhầm (O/0, B/8, S/5...), chuẩn hóa dạng 29A-12345
- Tự động phân loại xe máy / ô tô
- Lưu mẫu vào SQLite, hỗ trợ tìm kiếm và xóa
- Cảnh báo biển gần giống (lệch 1 ký tự), chặn lưu trùng biển hoặc trùng ảnh (SHA-256)
- Bảng thống kê lượt quét

## Công nghệ
Kotlin, Android Studio, ML Kit Text Recognition, SQLite, ViewBinding, Material Design

## Cài đặt
1. Clone repo: `git clone https://github.com/PhamNgocDat323/BienSoXe.git`
2. Mở bằng Android Studio, chờ Gradle đồng bộ xong
3. Chạy trên máy ảo hoặc điện thoại Android 7.0 trở lên

## Tác giả
Phạm Ngọc Đạt
