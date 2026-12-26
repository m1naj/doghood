"use client";

import type { RefObject } from "react";

type PhotoAttachButtonProps = {
  id: string;
  inputRef: RefObject<HTMLInputElement | null>;
  label: string;
  count: number;
  disabled: boolean;
  onChange: (files: FileList | null) => void;
};

/**
 * Paperclip attachment control: the native file input is visually hidden and
 * opened from an icon button, without verbose format/size helper copy.
 */
export function PhotoAttachButton({
  id,
  inputRef,
  label,
  count,
  disabled,
  onChange,
}: PhotoAttachButtonProps) {
  return (
    <div className="photo-attach">
      <label className="photo-attach__button" htmlFor={id} title={label}>
        <svg
          viewBox="0 0 24 24"
          width="21"
          height="21"
          fill="none"
          stroke="currentColor"
          strokeWidth="1.9"
          strokeLinecap="round"
          strokeLinejoin="round"
          aria-hidden="true"
        >
          <path d="m20.5 11.5-8.8 8.8a6 6 0 0 1-8.5-8.5l9.2-9.2a4 4 0 0 1 5.7 5.7l-9.2 9.2a2 2 0 0 1-2.8-2.8l8.5-8.5" />
        </svg>
        {count > 0 ? (
          <span className="photo-attach__count" aria-hidden="true">
            {count}
          </span>
        ) : null}
      </label>
      <input
        ref={inputRef}
        id={id}
        className="photo-attach__input"
        type="file"
        accept="image/jpeg,image/png,image/webp"
        multiple
        disabled={disabled}
        aria-label={label}
        onChange={(event) => onChange(event.target.files)}
      />
      {count > 0 ? (
        <span className="photo-attach__selected">Выбрано: {count}.</span>
      ) : null}
    </div>
  );
}
