"use client";

import { useRef, useState } from "react";
import { api, errorMessage, type LostPetReport } from "@/lib/api";

type LostPetPhotoControlProps = {
  token: string;
  report: LostPetReport;
  onUpdated: (report: LostPetReport) => void;
  onRemoved: (report: LostPetReport) => void;
  onNotice: (message: string) => void;
};

/**
 * Optional photo control for pending FOUND reports / LOST reports without a
 * linked dog profile. The server validates signature/size, scans with the
 * fail-closed antivirus and strips EXIF/GPS before private storage; photos are
 * visible only to the author and moderators until the report is approved.
 */
export function LostPetPhotoControl({
  token,
  report,
  onUpdated,
  onRemoved,
  onNotice,
}: LostPetPhotoControlProps) {
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [uploading, setUploading] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const inputRef = useRef<HTMLInputElement>(null);
  const inputId = `lost-pet-photo-${report.id}`;

  async function handleUpload(): Promise<void> {
    if (!selectedFile) {
      setError("Выберите файл фото (JPEG, PNG или WebP до 10 МБ).");
      return;
    }
    if (selectedFile.size > 10 * 1024 * 1024) {
      setError("Фото больше 10 МБ. Выберите файл меньшего размера.");
      return;
    }
    setUploading(true);
    setError(null);
    try {
      const updated = await api.uploadLostPetReportPhoto(token, report.id, selectedFile);
      onUpdated(updated);
      setSelectedFile(null);
      if (inputRef.current) inputRef.current.value = "";
      onNotice(
        report.photo
          ? "Фото объявления заменено. Оно проверено антивирусом и очищено от метаданных."
          : "Фото объявления загружено. Оно проверено антивирусом и очищено от метаданных.",
      );
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setUploading(false);
    }
  }

  async function handleDelete(): Promise<void> {
    setDeleting(true);
    setError(null);
    try {
      await api.deleteLostPetReportPhoto(token, report.id);
      onRemoved({ ...report, photo: null });
      setSelectedFile(null);
      if (inputRef.current) inputRef.current.value = "";
      onNotice("Фото объявления удалено.");
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setDeleting(false);
    }
  }

  const busy = uploading || deleting;

  return (
    <div className="lost-pet-photo-control">
      <div className="form-field">
        <label htmlFor={inputId}>Фото объявления (необязательно)</label>
        <input
          ref={inputRef}
          id={inputId}
          type="file"
          accept="image/jpeg,image/png,image/webp"
          disabled={busy}
          onChange={(event) => {
            setSelectedFile(event.target.files?.[0] ?? null);
            setError(null);
          }}
        />
        <p className="form-hint">
          JPEG, PNG или WebP до 10 МБ. Файл проходит проверку антивирусом, а EXIF/GPS и
          другие метаданные удаляются. Фото можно менять только до публикации объявления;
          для объявления с профилем собаки используется фото из профиля.
        </p>
      </div>
      {error ? (
        <p className="form-error" role="alert">
          {error}
        </p>
      ) : null}
      <div className="form-actions">
        <button
          type="button"
          className="button button--secondary"
          onClick={handleUpload}
          disabled={busy || !selectedFile}
        >
          {uploading
            ? "Загружаем и проверяем…"
            : report.photo
              ? "Заменить фото"
              : "Загрузить фото"}
        </button>
        {report.photo ? (
          <button
            type="button"
            className="button button--secondary"
            onClick={handleDelete}
            disabled={busy}
          >
            {deleting ? "Удаляем…" : "Удалить фото"}
          </button>
        ) : null}
      </div>
    </div>
  );
}
