import logging
from unittest.mock import MagicMock

import requests

import app.ingest.drive_sync as drive_sync
from tests.conftest import FakeRedis


class FakeResponse:
    def __init__(self, body=None, content=b"", status_code=200, url=""):
        self.body = body
        self.content = content
        self.status_code = status_code
        self.url = url

    def raise_for_status(self):
        if self.status_code >= 400:
            raise requests.HTTPError(f"{self.status_code} Client Error: Forbidden for url: {self.url}", response=self)

    def json(self):
        return self.body

    def iter_content(self, chunk_size):
        yield self.content

    def __enter__(self):
        return self

    def __exit__(self, *args):
        pass


def _session(files, refused=()):
    session = MagicMock()

    def get(url, params, **kwargs):
        if url == drive_sync.FILES_URL:
            return FakeResponse({"files": files})
        file_id = url.rsplit("/", 1)[1]
        if file_id in refused:
            return FakeResponse(status_code=403, url=f"{url}?alt=media&key={params['key']}")
        return FakeResponse(content=f"noi dung {file_id}".encode())

    session.get.side_effect = get
    return session


def test_downloads_only_new_or_changed_rynan_files(tmp_path):
    redis = FakeRedis()
    redis.set("ingest:drive:old", "2026-10-05T23:10:00Z")
    redis.set("ingest:drive:rerun", "2026-10-05T23:10:00Z")
    files = [
        {"id": "old", "name": "rynan_2026-10-04.csv", "modifiedTime": "2026-10-05T23:10:00Z"},
        {"id": "rerun", "name": "rynan_2026-10-05.csv", "modifiedTime": "2026-10-06T23:10:00Z"},
        {"id": "new", "name": "rynan_2026-10-06.csv", "modifiedTime": "2026-10-06T23:10:00Z"},
        {"id": "other", "name": "ghi-chu.csv", "modifiedTime": "2026-10-06T23:10:00Z"},
    ]

    downloaded = drive_sync.sync_drive("folder", "key", tmp_path, redis, _session(files), sleep=lambda s: None)

    assert downloaded == ["rynan_2026-10-06.csv", "rynan_2026-10-05.csv"]
    assert (tmp_path / "rynan_2026-10-06.csv").read_text() == "noi dung new"
    assert not list(tmp_path.glob("*.part"))
    assert redis.get("ingest:drive:new") == "2026-10-06T23:10:00Z"
    # Lần sau không tải lại
    assert drive_sync.sync_drive("folder", "key", tmp_path, redis, _session(files)) == []


def _days(n):
    return [{"id": f"d{i:02d}", "name": f"rynan_2026-10-{i:02d}.csv", "modifiedTime": "t"} for i in range(1, n + 1)]


def test_backlog_is_downloaded_newest_first_a_few_per_run_with_pauses(tmp_path, monkeypatch):
    monkeypatch.setattr(drive_sync, "MAX_DOWNLOADS_PER_RUN", 3)
    pauses = []
    redis = FakeRedis()

    first = drive_sync.sync_drive("folder", "key", tmp_path, redis, _session(_days(5)), sleep=pauses.append)
    second = drive_sync.sync_drive("folder", "key", tmp_path, redis, _session(_days(5)), sleep=pauses.append)

    assert first == ["rynan_2026-10-05.csv", "rynan_2026-10-04.csv", "rynan_2026-10-03.csv"]
    assert second == ["rynan_2026-10-02.csv", "rynan_2026-10-01.csv"]
    # Nghỉ giữa hai file, không nghỉ trước file đầu của mỗi lượt
    assert pauses == [drive_sync.DOWNLOAD_PAUSE_SECONDS] * 3


def test_refused_download_stops_the_run_without_logging_the_api_key(tmp_path, caplog):
    redis = FakeRedis()
    session = _session(_days(5), refused={"d04"})

    with caplog.at_level(logging.ERROR, logger=drive_sync.__name__):
        downloaded = drive_sync.sync_drive("folder", "bi-mat", tmp_path, redis, session, sleep=lambda s: None)

    # File mới nhất vẫn về; gặp 403 thì dừng, không thử 3 file còn lại
    assert downloaded == ["rynan_2026-10-05.csv"]
    assert session.get.call_count == 1 + 2
    assert redis.get("ingest:drive:d04") is None
    assert len(caplog.records) == 1
    assert "HTTP 403" in caplog.text and "bi-mat" not in caplog.text


def test_disabled_without_folder_or_key(tmp_path):
    session = MagicMock()
    assert drive_sync.sync_drive("", "key", tmp_path, FakeRedis(), session) == []
    assert drive_sync.sync_drive("folder", "", tmp_path, FakeRedis(), session) == []
    session.get.assert_not_called()


def test_redis_down_skips_the_run_instead_of_downloading_everything(tmp_path):
    redis = MagicMock()
    redis.get.side_effect = ConnectionError("redis down")
    files = [{"id": "new", "name": "rynan_2026-10-06.csv", "modifiedTime": "t"}]

    assert drive_sync.sync_drive("folder", "key", tmp_path, redis, _session(files)) == []
    assert not (tmp_path / "rynan_2026-10-06.csv").exists()
