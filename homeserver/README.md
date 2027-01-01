# Gehihi Tracker — Homeserver Sync Agent

Script siêu nhẹ (Node.js 22+, **không cần `npm install`**) chạy `agy usage --json` mỗi 5 phút trên homeserver và đẩy lên Cloudflare Worker.

## 1. Cấu hình

```bash
cp .env.example .env
chmod 600 .env
# Điền WORKER_URL và PUSH_TOKEN khớp với secret trên Cloudflare Worker
```

Kiểm tra nhanh (không đẩy dữ liệu):
```bash
node push-quota.mjs --dry-run
```

Đẩy thử 1 lần lên Cloudflare Worker:
```bash
node push-quota.mjs
```

## 2. Chạy tự động mỗi 5 phút (khuyên dùng: systemd timer)

```bash
sudo mkdir -p /opt/gehihi-tracker/homeserver
sudo cp -r . /opt/gehihi-tracker/homeserver/
# Sửa User=YOUR_LINUX_USER trong systemd/gehihi-tracker.service
sudo cp systemd/gehihi-tracker.service /etc/systemd/system/
sudo cp systemd/gehihi-tracker.timer /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now gehihi-tracker.timer
systemctl status gehihi-tracker.timer
```

Hoặc dùng **cron** (`crontab -e`):
```cron
*/5 * * * * /usr/bin/node /opt/gehihi-tracker/homeserver/push-quota.mjs >> /var/log/gehihi-tracker.log 2>&1
```
