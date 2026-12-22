import type { Attachment } from "@/lib/api";

type DogPhotoProps = {
  photo: Attachment | null;
  name: string;
  size?: "sm" | "md" | "lg";
};

/**
 * Signed URLs are short-lived remote URLs on the storage host, so the plain
 * <img> element is intentional here instead of the Next.js image optimizer.
 */
export function DogPhoto({ photo, name, size = "md" }: DogPhotoProps) {
  if (!photo) {
    return (
      <div
        className={`dog-photo dog-photo--${size} dog-photo--empty`}
        role="img"
        aria-label={`Нет фото питомца ${name}`}
      >
        <span aria-hidden="true">{name.trim().charAt(0).toUpperCase() || "•"}</span>
      </div>
    );
  }

  return (
    // eslint-disable-next-line @next/next/no-img-element
    <img
      className={`dog-photo dog-photo--${size}`}
      src={photo.downloadUrl}
      alt={`Фото питомца ${name}`}
    />
  );
}
