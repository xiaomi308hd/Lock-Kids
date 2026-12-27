# Khoá Trẻ Em (bản 0.3)

Sau khi điện thoại quét QR, biểu tượng app bị ẩn. Lưu trang quản lý vào dấu trang điện thoại.
Mất kết nối thì mở lại app bằng: adb shell am start -n com.mhd.kidsguard/.MainActivity

## GitHub (repo public)
1. Settings > Secrets and variables > Actions, tạo KEYSTORE_B64 và KEYSTORE_PASSWORD (lấy từ file SECRETS.txt).
2. Trong Termux:

       pkg install git unzip
       unzip KhoaTreEm.zip && cd TVTime
       git init && git add . && git commit -m "v0.2" && git branch -M main
       git remote add origin https://github.com/<tài-khoản>/TVTime.git
       git push -u origin main

Không bao giờ đưa SECRETS.txt lên repo. Hãy lưu lại một bản riêng.

## Cài lên TV (bật gỡ lỗi ADB trước)
    adb connect <IP-TV>:5555
    adb install -r app-debug.apk
    adb shell appops set com.mhd.kidsguard GET_USAGE_STATS allow
    adb shell appops set com.mhd.kidsguard SYSTEM_ALERT_WINDOW allow

Mở app, bấm "Thử tắt màn hình" và chấp nhận hộp thoại gỡ lỗi ADB trên TV
(chọn luôn cho phép). Bật lại TV rồi quét QR.

## Chưa có trong bản này
Giờ cấm, báo cáo, phần thưởng.

## Khoá ký (làm trước lần build đầu)
Repo > Settings > Secrets and variables > Actions > New repository secret
- Name: KEYSTORE_B64
- Secret: toàn bộ nội dung file KEYSTORE_B64.txt

Không commit file này hay file .keystore lên repo.

## Bật chống gỡ (sau khi cài)
Đăng xuất mọi tài khoản trên TV (Mi, Google), rồi chạy:

    adb shell dpm set-device-owner com.mhd.kidsguard/.AdminReceiver

Mở lại app, thấy "Chống gỡ: BẬT" là được. Muốn gỡ: nhập PIN, bấm "Cho phép gỡ app".
PIN được cấp ở lần quét QR đầu tiên, bố mẹ hãy quét ngay sau khi cài.
