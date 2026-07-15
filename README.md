# 💬 WenChat - Giải pháp Chat Doanh nghiệp thời gian thực (Enterprise Real-time Desktop Chat Solution)
> Ứng dụng chat bảo mật, đa nền tảng dạng Client-Server hỗ trợ trao đổi thông tin nội bộ, gửi file dung lượng cao, cuộc gọi thoại và tương tác thời gian thực.

---

## 🛠️ Kiến trúc hệ thống & Công nghệ sử dụng

Hệ thống được thiết kế theo mô hình **Client-Server** chia làm hai phần độc lập:

1. **Backend (Server)**:
   * **Framework**: Spring Boot 3.x
   * **Giao thức**: WebSocket (STOMP) & REST APIs
   * **Cơ sở dữ liệu**: MySQL
   * **Bảo mật**: JWT (JSON Web Token), Spring Security
   * **Quản lý dự án**: Maven

2. **Frontend (Client)**:
   * **Công nghệ**: JavaFX (JDK 21)
   * **Thư viện giao diện**: AtlantaFX (Primer Light), JFoenix
   * **Giao tiếp**: Spring WebSocket Client, Jakarta WebSocket
   * **Tiện ích**: Hỗ trợ ghi âm gửi tin nhắn thoại (Voice Message), truyền tải file.

---

## 📂 Cấu trúc thư mục dự án

```text
DESTOP_CHAT-REALTIME/
├── backend/            # Mã nguồn Spring Boot Server
│   ├── src/            # Controllers, Services, Repositories, Entities, WebSockets
│   └── pom.xml         # Quản lý thư viện backend
├── demo/               # Mã nguồn JavaFX Desktop Client
│   ├── src/            # Giao diện người dùng (UI), kết nối WebSocket Client
│   └── pom.xml         # Quản lý thư viện client
└── .gitignore          # File cấu hình bỏ qua các file rác khi đẩy lên Git
```

---

## 🚀 Hướng dẫn cài đặt & Chạy cục bộ (Localhost)

### 1. Chuẩn bị Cơ sở dữ liệu (MySQL)
* Tạo một cơ sở dữ liệu mới trong MySQL với tên: `chat_realtime_db`.
* Cấu hình thông tin kết nối (Username/Password) trong file:
  [backend/src/main/resources/application.properties](file:///e:/Nhóm_10_Đề tài 8_22CN1/Wenchat/Wenchat/backend/src/main/resources/application.properties)
  ```properties
  spring.datasource.url=jdbc:mysql://localhost:3306/chat_realtime_db?characterEncoding=UTF-8&serverTimezone=UTC
  spring.datasource.username=YOUR_MYSQL_USERNAME
  spring.datasource.password=YOUR_MYSQL_PASSWORD
  ```

### 2. Khởi chạy Backend Server
Mở terminal tại thư mục gốc của dự án và chạy:
```bash
cd backend
mvn spring-boot:run
```
*Server sẽ chạy tại cổng mặc định `8081`.*

### 3. Khởi chạy Desktop Client
Mở một cửa sổ terminal khác tại thư mục gốc và chạy:
```bash
cd demo
mvn compile exec:java
```

---

## 🌐 Hướng dẫn cấu hình kết nối nhiều máy qua Radmin VPN

Nếu bạn muốn chạy Backend trên **Máy A (máy chủ)** và cho phép các **Máy B, Máy C (máy trạm)** ở nơi khác kết nối vào phòng chat, hãy thực hiện cấu hình mạng LAN ảo qua Radmin VPN theo hướng dẫn sau:

### Bước 1: Thiết lập mạng Radmin VPN
1. Tải và cài đặt [Radmin VPN](https://www.radmin-vpn.com/) trên tất cả các máy tham gia chat.
2. Trên **Máy A (Server)**:
   * Mở Radmin VPN -> Chọn **Network** -> **Create new network**.
   * Thiết lập tên phòng (Network Name) và Mật khẩu.
3. Trên **Máy B, C (Clients)**:
   * Chọn **Network** -> **Join existing network**.
   * Nhập tên phòng và mật khẩu của Máy A để tham gia chung mạng ảo.
4. Ghi lại địa chỉ **IP Radmin VPN của Máy A** (địa chỉ IP dạng `26.x.x.x` hiển thị cạnh tên máy A trên giao diện Radmin).

### Bước 2: Cấu hình trên máy chủ (Máy A)
Đảm bảo thuộc tính địa chỉ server trong file [application.properties](file:///e:/Nhóm_10_Đề tài 8_22CN1/Wenchat/Wenchat/backend/src/main/resources/application.properties) của máy A được cấu hình để lắng nghe tất cả các IP kết nối tới:
```properties
server.address=0.0.0.0
server.port=8081
```

### Bước 3: Cấu hình trên các máy trạm (Máy B, C)
Trước khi chạy Client trên máy B và C, bạn cần trỏ kết nối về IP của Máy A.
1. Mở file [config.properties](file:///e:/Nhóm_10_Đề tài 8_22CN1/Wenchat/Wenchat/demo/src/main/resources/config.properties) trên các máy client.
2. Thay đổi giá trị `server.url` thành IP Radmin VPN của **Máy A** đã ghi lại ở Bước 1:
   ```properties
   # Ví dụ IP Radmin VPN của máy A là 26.6.143.150
   server.url=http://26.6.143.150:8081
   ```
3. Chạy Client trên các máy trạm bằng lệnh:
   ```bash
   mvn compile exec:java
   ```
   *Bây giờ các máy khách đã có thể đăng ký, đăng nhập và trò chuyện trực tiếp với nhau thông qua server chạy trên Máy A.*
