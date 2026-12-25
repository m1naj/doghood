"use client";

import type { Attachment } from "@/lib/api";

type PostPhotoGridProps = {
  photos?: Attachment[] | null;
  ariaLabel?: string;
  altPrefix?: string;
  className?: string;
};

/**
 * Renders short-lived signed photo URLs returned by the API. The backend never
 * exposes storage keys, original filenames or EXIF/GPS metadata.
 */
export function PostPhotoGrid({
  photos,
  ariaLabel = "Фото к публикации",
  altPrefix = "Фото к публикации",
  className,
}: PostPhotoGridProps) {
  if (!photos || photos.length === 0) {
    return null;
  }
  return (
    <div
      className={`post-photos${className ? ` ${className}` : ""}`}
      role="group"
      aria-label={ariaLabel}
    >
      {photos.map((photo, index) => (
        <figure className="post-photo" key={photo.id}>
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img
            className="post-photo__image"
            src={photo.downloadUrl}
            alt={`${altPrefix} ${index + 1}`}
            loading="lazy"
          />
        </figure>
      ))}
    </div>
  );
}
