import type { DogProfile, DogSex } from "@/lib/api";

const SEX_LABELS: Record<DogSex, string> = {
  MALE: "Мальчик",
  FEMALE: "Девочка",
  UNKNOWN: "Пол не указан",
};

export function dogSexLabel(sex: DogSex): string {
  return SEX_LABELS[sex] ?? SEX_LABELS.UNKNOWN;
}

export function dogSummary(dog: DogProfile): string {
  const parts: string[] = [];

  if (dog.breed) {
    parts.push(dog.breed);
  }

  parts.push(dogSexLabel(dog.sex));

  if (dog.birthDate) {
    parts.push(formatDogBirthDate(dog.birthDate));
  }

  return parts.join(" · ");
}

export function formatDogBirthDate(value: string): string {
  const date = new Date(value);

  if (Number.isNaN(date.getTime())) {
    return value;
  }

  return new Intl.DateTimeFormat("ru-RU", {
    day: "numeric",
    month: "long",
    year: "numeric",
  }).format(date);
}
