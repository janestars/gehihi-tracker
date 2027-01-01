# Gehihi Tracker

**Samsung One UI 9 Frosted-Glass Android Widget** theo dõi **Antigravity Gemini Quota (5-Hour & Weekly + đồng hồ đếm ngược reset)** và **OpenRouter Credits (bật/tắt bằng API)**, tối ưu cho **Galaxy Z Fold 5** (Cover Screen `4×1` & Main Screen `4×2`) và đồng bộ kính mờ native với các widget gốc của Samsung.

<p align="center">
  <img src="docs/mockups/widget-variants.jpg" alt="Gehihi Tracker One UI 9 Widget Variants" width="100%" />
</p>
<p align="center">
  <img src="docs/mockups/widget-settings-fold5.jpg" alt="Gehihi Tracker Settings and Galaxy Z Fold 5 Responsive Layouts" width="100%" />
</p>

## Kiến trúc hệ thống

```text
┌─────────────────────────┐    POST /api/push (mỗi 5p)    ┌──────────────────────────────┐
│  Homeserver (Linux/Mac) │ ─────────────────────────────▶│  Cloudflare Worker + KV      │
│  agy usage --json       │    Bearer PUSH_TOKEN          │  • Lưu Gemini 5h & Weekly    │
│  (systemd timer / cron) │                               │  • Proxy OpenRouter /credits │
└─────────────────────────┘                               └──────────────┬───────────────┘
                                                                         │ GET /api/status (mỗi 5p)
                                                                         │ Bearer READ_TOKEN
                                                                         ▼
                                                          ┌──────────────────────────────┐
                                                          │  Galaxy Z Fold 5 (One UI 9)  │
                                                          │  • Native Frosted Blur       │
                                                          │  • Cover 4×1 / Main 4×2      │
                                                          │  • Widget Stack compatible   │
                                                          └──────────────────────────────┘
```

## Tính năng nổi bật

- **Native One UI 9 Frosted Glass Blur:** Dùng `@android:id/background` + `app:widgetStyle="colorful"` + `app:widgetSize` để kích hoạt blur nền wallpaper thật của One UI Home, đồng bộ hoàn toàn khi đặt cạnh Weather/Battery/Calendar hoặc ghép chung vào **Widget Stack**.
- **Tối ưu Galaxy Z Fold 5:** Tự động chuyển giữa giao diện gọn **Cover Screen (`4×1`)** và đầy đủ **Main Screen (`4×2`)** khi resize hoặc đổi màn hình.
- **Thanh ngang kèm đồng hồ đếm ngược:** Hiển thị thanh tiến độ bo tròn cho **5-Hour Limit** và **Weekly Limit** kèm thời gian reset (`Resets in 2h 14m`, `Resets in 3d 18h`). Tự đổi màu **vàng cam** khi `< 30%` và **đỏ san hô** khi `< 15%`.
- **Tự động cập nhật mỗi 5 phút & tiết kiệm pin:** Kết hợp `AlarmManager` 5 phút khi màn hình bật + `WorkManager` 15 phút dự phòng + nút **Refresh** ngay trên widget.
- **Bật/Tắt OpenRouter Credits:** Tích hợp sẵn công tắc trong *Widget settings*; hỗ trợ lưu `OPENROUTER_API_KEY` an toàn ngay trên Cloudflare Worker (khuyên dùng) hoặc nhập trực tiếp trên app Android.

---

## Hướng dẫn triển khai nhanh

### Bước 1: Deploy Cloudflare Worker + KV (`worker/`)

```bash
cd worker
npm install

# Tạo KV namespace và dán ID vào worker/wrangler.jsonc
npx wrangler kv namespace create GEHIHI_KV

# Tạo 2 token ngẫu nhiên mạnh và lưu secret trên Cloudflare
npx wrangler secret put PUSH_TOKEN
npx wrangler secret put READ_TOKEN

# (Tuỳ chọn) Lưu OpenRouter API / Management key trên Worker để không phải lưu trên điện thoại
npx wrangler secret put OPENROUTER_API_KEY

# Deploy lên Cloudflare
npm run deploy
```

### Bước 2: Cài Sync 5 phút trên Homeserver (`homeserver/`)

Đảm bảo `agy` CLI đã đăng nhập sẵn trên homeserver (`agy usage --json` chạy được):

```bash
cd homeserver
cp .env.example .env
chmod 600 .env
# Điền WORKER_URL và PUSH_TOKEN khớp Bước 1

# Test thử
node push-quota.mjs --dry-run
node push-quota.mjs
```

Xem chi tiết cài đặt `systemd timer` (`OnCalendar=*:0/5`) hoặc `cron` tại [`homeserver/README.md`](homeserver/README.md).

### Bước 3: Cài App Android lên Galaxy Z Fold 5 (`android/`)

- **Cách nhanh nhất:** Vào tab **Actions** trên GitHub repo này → chọn workflow **Build Gehihi Tracker** mới nhất → tải artifact **`gehihi-tracker-debug-apk`** về cài trực tiếp lên Fold 5.
- **Hoặc tự build:**
  ```bash
  cd android
  ./gradlew assembleDebug
  # File APK nằm tại: android/app/build/outputs/apk/debug/app-debug.apk
  ```
- **Thiết lập trên Fold 5:**
  1. Mở **Gehihi Tracker** → điền **Worker URL** + **Read Token** → bấm **Save & Sync Now**.
  2. Bật/tắt **OpenRouter Credits** tuỳ nhu cầu.
  3. Bấm **Open App Battery Settings** → chọn **Unrestricted (Không hạn chế)** để lịch đồng bộ 5 phút chạy mượt trên One UI 9.
  4. Bấm **Add Widget** (hoặc nhấn giữ màn hình chính → *Widgets* → *Gehihi Tracker*). Nhấn giữ widget → *Settings* để chỉnh độ mờ & màu nền khớp với các widget Samsung khác.

---

## Cấu trúc thư mục

| Thư mục | Mô tả |
|---|---|
| `worker/` | Cloudflare Worker (TypeScript, `wrangler.jsonc`, KV, timing-safe auth, Workers Logs & Traces, Vitest) |
| `homeserver/` | Node 22 zero-dependency pusher chạy `agy usage --json` + `systemd` 5 phút + Docker Compose |
| `android/` | Native Android Kotlin + Jetpack Compose + One UI 9 native blur `AppWidgetProvider` |
| `docs/mockups/` | Hình ảnh mockup thiết kế giao diện One UI 9 |
