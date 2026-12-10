"""
Tải file rynan_YYYY-MM-DD.csv mới từ folder Google Drive (GDRIVE_FOLDER_ID) vào thư mục inbox.
GitHub Actions (.github/workflows/rynan-daily.yml) tải file lên folder mỗi ngày; job inbox nạp vào DB.
Folder phải đặt quyền "Bất kỳ ai có đường liên kết" vì job đọc bằng API key, không đăng nhập.
"""

import logging
import os
import re
import time
from pathlib import Path

import requests

from app.cache import get_redis
from app.config import get_settings

logger = logging.getLogger(__name__)

FILES_URL = "https://www.googleapis.com/drive/v3/files"
NAME_PATTERN = re.compile(r"^rynan_\d{4}-\d{2}-\d{2}\.csv$")
# ingest:drive:<file id> = modifiedTime đã tải; file bị ghi đè trên Drive (chạy lại ngày đó) thì tải lại
DONE_KEY = "ingest:drive:{}"
# Tải dồn cả nghìn file liền nhau thì Google coi là bot và trả 403 cho mọi file của IP đó hàng giờ liền.
# Nên mỗi lượt tải tối đa MAX_DOWNLOADS_PER_RUN file, nghỉ DOWNLOAD_PAUSE_SECONDS giữa hai file,
# và dừng cả lượt ngay khi Google từ chối (403/429) thay vì thử tiếp từng file.
MAX_DOWNLOADS_PER_RUN = 200
DOWNLOAD_PAUSE_SECONDS = 2.0
REFUSED_STATUSES = {403, 429}


def list_files(folder_id: str, api_key: str, session=requests) -> list:
    files, page_token = [], None
    while True:
        params = {
            "q": f"'{folder_id}' in parents and trashed = false",
            "fields": "nextPageToken, files(id, name, modifiedTime)",
            "pageSize": 1000,
            "key": api_key,
        }
        if page_token:
            params["pageToken"] = page_token
        response = session.get(FILES_URL, params=params, timeout=(10, 60))
        response.raise_for_status()
        body = response.json()
        files.extend(body.get("files", []))
        page_token = body.get("nextPageToken")
        if not page_token:
            return files


def download(file: dict, api_key: str, inbox: Path, session=requests) -> Path:
    # Ghi ra .part rồi đổi tên: job inbox chỉ nhận .csv nên không bao giờ đọc file đang tải dở
    target = inbox / file["name"]
    part = target.with_name(target.name + ".part")
    with session.get(f"{FILES_URL}/{file['id']}", params={"alt": "media", "key": api_key},
                     stream=True, timeout=(10, 300)) as response:
        response.raise_for_status()
        with open(part, "wb") as f:
            for chunk in response.iter_content(chunk_size=1 << 20):
                f.write(chunk)
    os.replace(part, target)
    return target


def _status(error):
    # Không ghi str(error) của requests: trong đó có URL kèm API key
    response = getattr(error, "response", None)
    return response.status_code if response is not None else None


def sync_drive(folder_id=None, api_key=None, inbox_dir=None, redis_client=None, session=requests,
               sleep=time.sleep) -> list:
    """Trả về tên các file vừa tải vào inbox."""
    settings = get_settings()
    folder_id = folder_id if folder_id is not None else settings.gdrive_folder_id
    api_key = api_key if api_key is not None else settings.gdrive_api_key
    if not folder_id or not api_key:
        return []

    inbox = Path(inbox_dir or settings.ingest_inbox_dir)
    inbox.mkdir(parents=True, exist_ok=True)
    redis_client = redis_client or get_redis()

    try:
        files = [f for f in list_files(folder_id, api_key, session) if NAME_PATTERN.match(f["name"])]
        done = {f["id"]: redis_client.get(DONE_KEY.format(f["id"])) for f in files}
    except Exception as e:
        # Redis hỏng mà vẫn chạy thì lần nào cũng tải lại cả folder; đợi lần sau
        logger.error(f"Không đọc được folder Google Drive hoặc Redis: {type(e).__name__} {_status(e) or ''}")
        return []

    # Mới nhất trước: khi đang lấy bù nhiều ngày, file của hôm qua vẫn về ngay ở lượt đầu
    pending = sorted((f for f in files if done[f["id"]] != f["modifiedTime"]),
                     key=lambda f: f["name"], reverse=True)
    downloaded = []
    for i, file in enumerate(pending[:MAX_DOWNLOADS_PER_RUN]):
        if i:
            sleep(DOWNLOAD_PAUSE_SECONDS)
        try:
            download(file, api_key, inbox, session)
            redis_client.set(DONE_KEY.format(file["id"]), file["modifiedTime"])
            downloaded.append(file["name"])
        except requests.HTTPError as e:
            status = _status(e)
            if status in REFUSED_STATUSES:
                logger.error(f"Google Drive từ chối tải {file['name']} (HTTP {status}), dừng lượt này "
                             f"và thử lại ở lượt sau; còn {len(pending) - len(downloaded)} file chưa tải")
                break
            logger.error(f"Tải {file['name']} từ Google Drive thất bại: HTTP {status}")
        except Exception as e:
            logger.error(f"Tải {file['name']} từ Google Drive thất bại: {type(e).__name__}")
    if downloaded:
        logger.info(f"Đã tải {len(downloaded)} file từ Google Drive vào inbox "
                    f"({downloaded[-1]} → {downloaded[0]}), còn {len(pending) - len(downloaded)} file chờ")
    return downloaded
