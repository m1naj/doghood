export type City = {
  id: string;
  name: string;
  countryCode: string;
  timeZone: string;
  demo: boolean;
};

export type OwnerProfile = {
  id: string;
  email: string;
  city: City | null;
  locale: string;
  onboardingCompleted: boolean;
};

export type AuthResponse = {
  token: string;
  tokenType: string;
  expiresAt: string;
  profile: OwnerProfile;
};

export type DogSex = "MALE" | "FEMALE" | "UNKNOWN";

export type Attachment = {
  id: string;
  mimeType: string;
  sizeBytes: number;
  createdAt: string;
  downloadUrl: string;
  downloadUrlExpiresAt: string;
};

export type DogProfile = {
  id: string;
  name: string;
  breed: string | null;
  birthDate: string | null;
  sex: DogSex;
  notes: string | null;
  publicProfile: boolean;
  photo: Attachment | null;
  createdAt: string;
  updatedAt: string;
};

export type DogProfileInput = {
  name: string;
  breed?: string | null;
  birthDate?: string | null;
  sex?: DogSex | null;
  notes?: string | null;
};

export type PublicDogProfile = {
  id: string;
  name: string;
  breed: string | null;
  sex: DogSex;
  ageMonths: number | null;
  photo: Attachment | null;
};

export type HealthEventType =
  | "VACCINATION"
  | "TREATMENT"
  | "VISIT"
  | "PROCEDURE"
  | "WEIGHT"
  | "NOTE";

export type HealthEvent = {
  id: string;
  dogId: string;
  type: HealthEventType;
  eventDate: string;
  notes: string | null;
  weightKg: number | null;
  attachment: Attachment | null;
  createdAt: string;
};

export type HealthEventInput = {
  type: HealthEventType;
  eventDate: string;
  notes?: string | null;
  weightKg?: number | null;
  attachmentId?: string | null;
};

export type ReminderRecurrence =
  | "NONE"
  | "DAILY"
  | "WEEKLY"
  | "MONTHLY"
  | "YEARLY";

export type ReminderStatus = "ACTIVE" | "COMPLETED";

export type ReminderCompletion = {
  id: string;
  dueAt: string;
  completedAt: string;
  nextDueAt: string | null;
};

export type Reminder = {
  id: string;
  dogId: string;
  dogName: string;
  title: string;
  dueAt: string;
  timeZone: string;
  recurrence: ReminderRecurrence;
  status: ReminderStatus;
  createdAt: string;
  updatedAt: string;
  history: ReminderCompletion[];
};

export type ReminderInput = {
  dogId: string;
  title: string;
  dueLocal: string;
  recurrence: ReminderRecurrence;
};

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;

  constructor(status: number, code: string, message: string) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.code = code;
  }
}

const API_BASE = process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080";

const PUBLIC_MESSAGES: Record<string, string> = {
  invalid_credentials: "Неверный email или пароль",
  email_already_used: "Этот email уже зарегистрирован",
  unauthenticated: "Войдите в аккаунт",
  validation_error: "Проверьте данные формы",
  invalid_request: "Некорректный запрос",
  city_not_found: "Город не найден",
  dog_not_found: "Профиль собаки не найден",
  unsupported_locale: "Этот язык пока недоступен",
  file_too_large: "Файл больше 10 МБ",
  unsupported_file_type:
    "Неподдерживаемый тип файла. Для фото — JPEG, PNG или WebP; для вложений — также PDF",
  empty_file: "Файл пустой",
  attachment_not_found: "Вложение не найдено",
  attachment_already_used: "Это вложение уже прикреплено к другой записи",
  reminder_not_found: "Напоминание не найдено",
  reminder_not_active: "Напоминание уже выполнено",
  reminder_in_past: "Выберите время в будущем",
  timezone_unavailable:
    "Сначала укажите город в профиле — от него зависит часовой пояс напоминаний",
  unsupported_media_type: "Неподдерживаемый формат запроса",
  network_error: "Не удалось связаться с сервером.",
};

function messageForCode(code: string, fallback?: string): string {
  return (
    PUBLIC_MESSAGES[code] ??
    fallback ??
    "Не удалось выполнить запрос. Попробуйте ещё раз."
  );
}

async function toApiError(response: Response): Promise<ApiError> {
  try {
    const body = (await response.json()) as { code?: string; message?: string };
    const code = body.code ?? "request_failed";
    return new ApiError(response.status, code, messageForCode(code));
  } catch {
    return new ApiError(response.status, "request_failed", messageForCode("request_failed"));
  }
}

async function request<T>(
  path: string,
  options: RequestInit = {},
  token?: string | null,
): Promise<T> {
  let response: Response;
  const isMultipart =
    typeof FormData !== "undefined" && options.body instanceof FormData;

  try {
    response = await fetch(`${API_BASE}${path}`, {
      ...options,
      headers: {
        ...(isMultipart ? {} : { "Content-Type": "application/json" }),
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...options.headers,
      },
    });
  } catch {
    throw new ApiError(0, "network_error", "Не удалось связаться с сервером.");
  }

  if (!response.ok) {
    throw await toApiError(response);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return (await response.json()) as T;
}

export function errorMessage(error: unknown): string {
  return error instanceof ApiError
    ? error.message
    : "Не удалось выполнить запрос. Попробуйте ещё раз.";
}

function uploadForm(file: File): FormData {
  const form = new FormData();
  form.append("file", file);
  return form;
}

export const api = {
  register(email: string, password: string) {
    return request<AuthResponse>("/api/v1/auth/register", {
      method: "POST",
      body: JSON.stringify({ email, password }),
    });
  },

  login(email: string, password: string) {
    return request<AuthResponse>("/api/v1/auth/login", {
      method: "POST",
      body: JSON.stringify({ email, password }),
    });
  },

  logout(token: string) {
    return request<void>("/api/v1/auth/logout", { method: "POST" }, token);
  },

  getMe(token: string) {
    return request<OwnerProfile>("/api/v1/me", { method: "GET" }, token);
  },

  getCities(token: string) {
    return request<City[]>("/api/v1/cities", { method: "GET" }, token);
  },

  completeOnboarding(token: string, cityId: string, locale: string) {
    return request<OwnerProfile>(
      "/api/v1/me/onboarding",
      {
        method: "PATCH",
        body: JSON.stringify({ cityId, locale }),
      },
      token,
    );
  },

  getDogs(token: string) {
    return request<DogProfile[]>("/api/v1/dogs", { method: "GET" }, token);
  },

  createDog(token: string, input: DogProfileInput) {
    return request<DogProfile>(
      "/api/v1/dogs",
      {
        method: "POST",
        body: JSON.stringify(input),
      },
      token,
    );
  },

  getDog(token: string, dogId: string) {
    return request<DogProfile>(`/api/v1/dogs/${dogId}`, { method: "GET" }, token);
  },

  updateDog(token: string, dogId: string, input: DogProfileInput) {
    return request<DogProfile>(
      `/api/v1/dogs/${dogId}`,
      {
        method: "PUT",
        body: JSON.stringify(input),
      },
      token,
    );
  },

  deleteDog(token: string, dogId: string) {
    return request<void>(`/api/v1/dogs/${dogId}`, { method: "DELETE" }, token);
  },

  updateDogVisibility(token: string, dogId: string, publicProfile: boolean) {
    return request<DogProfile>(
      `/api/v1/dogs/${dogId}/visibility`,
      {
        method: "PATCH",
        body: JSON.stringify({ publicProfile }),
      },
      token,
    );
  },

  uploadDogPhoto(token: string, dogId: string, file: File) {
    return request<DogProfile>(
      `/api/v1/dogs/${dogId}/photo`,
      {
        method: "PUT",
        body: uploadForm(file),
      },
      token,
    );
  },

  deleteDogPhoto(token: string, dogId: string) {
    return request<void>(`/api/v1/dogs/${dogId}/photo`, { method: "DELETE" }, token);
  },

  getPublicDog(token: string, dogId: string) {
    return request<PublicDogProfile>(`/api/v1/public/dogs/${dogId}`, { method: "GET" }, token);
  },

  uploadAttachment(token: string, dogId: string, file: File) {
    return request<Attachment>(
      `/api/v1/dogs/${dogId}/attachments`,
      {
        method: "POST",
        body: uploadForm(file),
      },
      token,
    );
  },

  getHealthEvents(token: string, dogId: string) {
    return request<HealthEvent[]>(
      `/api/v1/dogs/${dogId}/health-events`,
      { method: "GET" },
      token,
    );
  },

  createHealthEvent(token: string, dogId: string, input: HealthEventInput) {
    return request<HealthEvent>(
      `/api/v1/dogs/${dogId}/health-events`,
      {
        method: "POST",
        body: JSON.stringify(input),
      },
      token,
    );
  },

  deleteHealthEvent(token: string, dogId: string, eventId: string) {
    return request<void>(
      `/api/v1/dogs/${dogId}/health-events/${eventId}`,
      { method: "DELETE" },
      token,
    );
  },

  getReminders(token: string, dogId?: string) {
    const query = dogId ? `?dogId=${encodeURIComponent(dogId)}` : "";
    return request<Reminder[]>(`/api/v1/reminders${query}`, { method: "GET" }, token);
  },

  createReminder(token: string, input: ReminderInput) {
    return request<Reminder>(
      "/api/v1/reminders",
      {
        method: "POST",
        body: JSON.stringify(input),
      },
      token,
    );
  },

  completeReminder(token: string, reminderId: string) {
    return request<Reminder>(
      `/api/v1/reminders/${reminderId}/complete`,
      { method: "POST" },
      token,
    );
  },

  deleteReminder(token: string, reminderId: string) {
    return request<void>(`/api/v1/reminders/${reminderId}`, { method: "DELETE" }, token);
  },
};
