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

export type DogProfile = {
  id: string;
  name: string;
  breed: string | null;
  birthDate: string | null;
  sex: DogSex;
  notes: string | null;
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
};

function messageForCode(code: string, fallback?: string): string {
  return PUBLIC_MESSAGES[code] ?? fallback ?? "Не удалось выполнить запрос. Попробуйте ещё раз.";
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

  try {
    response = await fetch(`${API_BASE}${path}`, {
      ...options,
      headers: {
        "Content-Type": "application/json",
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
  return error instanceof ApiError ? error.message : "Не удалось выполнить запрос. Попробуйте ещё раз.";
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
    return request<OwnerProfile>("/api/v1/me/onboarding", {
      method: "PATCH",
      body: JSON.stringify({ cityId, locale }),
    }, token);
  },

  getDogs(token: string) {
    return request<DogProfile[]>("/api/v1/dogs", { method: "GET" }, token);
  },

  createDog(token: string, input: DogProfileInput) {
    return request<DogProfile>("/api/v1/dogs", {
      method: "POST",
      body: JSON.stringify(input),
    }, token);
  },

  getDog(token: string, dogId: string) {
    return request<DogProfile>(`/api/v1/dogs/${dogId}`, { method: "GET" }, token);
  },

  updateDog(token: string, dogId: string, input: DogProfileInput) {
    return request<DogProfile>(`/api/v1/dogs/${dogId}`, {
      method: "PUT",
      body: JSON.stringify(input),
    }, token);
  },

  deleteDog(token: string, dogId: string) {
    return request<void>(`/api/v1/dogs/${dogId}`, { method: "DELETE" }, token);
  },
};
