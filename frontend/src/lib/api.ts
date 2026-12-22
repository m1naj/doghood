export type UserRole = "USER" | "MODERATOR" | "ADMIN";

export type City = {
  id: string;
  name: string;
  region: string | null;
  countryCode: string;
  timeZone: string;
  demo: boolean;
  centerLat: number | null;
  centerLon: number | null;
};

export type OwnerProfile = {
  id: string;
  email: string;
  city: City | null;
  locale: string;
  onboardingCompleted: boolean;
  role: UserRole;
  emailVerified: boolean;
};

export type AuthResponse = {
  token: string;
  tokenType: string;
  expiresAt: string;
  profile: OwnerProfile;
};

export type RegisterResponse = {
  email: string;
  verificationSent: boolean;
};

export type ResendVerificationResponse = {
  status: string;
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

export type PlaceCategory = {
  id: string;
  slug: string;
  name: string;
};

export type PlaceAttributeKey =
  | "DOGS_ALLOWED"
  | "OFF_LEASH"
  | "WATER_BOWL"
  | "TERRACE_ALLOWED"
  | "ENTRY_FEE"
  | "APPOINTMENT_REQUIRED"
  | "MUZZLE_REQUIRED";

export type AttributeSource = "DEMO_FIXTURE" | "MODERATOR" | "BUSINESS_OWNER";

export type PlaceAttribute = {
  key: PlaceAttributeKey;
  value: string;
  source: AttributeSource;
  updatedAt: string;
};

export type PlaceVerificationStatus =
  | "USER_SUBMITTED"
  | "BUSINESS_CLAIMED"
  | "MODERATOR_VERIFIED"
  | "NEEDS_REVIEW"
  | "REJECTED";

export type PlaceSource =
  | "DEMO_FIXTURE"
  | "USER_SUGGESTION"
  | "BUSINESS_OWNER"
  | "MODERATOR_IMPORT";

export type PlaceSummary = {
  id: string;
  category: PlaceCategory;
  name: string;
  address: string;
  lat: number;
  lon: number;
  distanceMeters: number;
  verificationStatus: PlaceVerificationStatus;
  demo: boolean;
  lastVerifiedAt: string | null;
  attributes: PlaceAttribute[];
};

export type PlaceDetail = {
  id: string;
  category: PlaceCategory;
  name: string;
  address: string;
  lat: number;
  lon: number;
  description: string | null;
  visitingRules: string | null;
  phone: string | null;
  website: string | null;
  openingHours: string | null;
  source: PlaceSource;
  verificationStatus: PlaceVerificationStatus;
  demo: boolean;
  lastVerifiedAt: string | null;
  attributes: PlaceAttribute[];
  createdAt: string;
  updatedAt: string;
};

export type PlaceSearchResponse = {
  items: PlaceSummary[];
  total: number;
  limit: number;
  offset: number;
};

export type PlaceSearchParams = {
  lat: number;
  lon: number;
  radiusMeters?: number;
  category?: string;
  q?: string;
  attributes?: string[];
  onlyVerified?: boolean;
  limit?: number;
  offset?: number;
};

export type PlaceSuggestionStatus = "PENDING" | "APPROVED" | "REJECTED";

export type PlaceSuggestion = {
  id: string;
  placeId: string;
  status: PlaceSuggestionStatus;
  name: string;
  category: PlaceCategory;
  address: string;
  lat: number;
  lon: number;
  createdAt: string;
  updatedAt: string;
  moderatedAt: string | null;
};

export type PlaceSuggestionInput = {
  name: string;
  categorySlug: string;
  address: string;
  lat: number;
  lon: number;
  description?: string;
  visitingRules?: string;
  phone?: string;
  website?: string;
  openingHours?: string;
};

export type ReviewModerationStatus = "NEEDS_REVIEW" | "PUBLISHED" | "REJECTED";

export type PlaceReview = {
  id: string;
  placeId: string;
  rating: number;
  text: string;
  moderationStatus: ReviewModerationStatus;
  createdAt: string;
  updatedAt: string;
};

export type PlaceReviewPage = {
  items: PlaceReview[];
  total: number;
  averageRating: number | null;
  limit: number;
  offset: number;
};

export type PlaceReviewInput = {
  rating: number;
  text: string;
};

export type ModerationItemType =
  | "PLACE_SUGGESTION"
  | "PLACE_REVIEW"
  | "LOST_PET_REPORT"
  | "COMMUNITY_POST";

export type CommunityPostStatus = "NEEDS_REVIEW" | "PUBLISHED" | "REJECTED";

export type CommunityPost = {
  id: string;
  body: string;
  cityId: string;
  cityName: string;
  status: CommunityPostStatus;
  createdAt: string;
  updatedAt: string;
  publishedAt: string | null;
  moderatedAt: string | null;
};

export type CommunityPostPage = {
  items: CommunityPost[];
  total: number;
  limit: number;
  offset: number;
};

export type CommunityPostInput = {
  body: string;
};

export type ModerationCommunityPost = {
  postId: string;
  body: string;
  cityName: string;
};

export type LostPetReportType = "LOST" | "FOUND";

export type LostPetReportStatus =
  | "NEEDS_REVIEW"
  | "ACTIVE"
  | "CLOSED"
  | "REJECTED"
  | "EXPIRED";

export type LostPetDogPreview = {
  name: string;
  breed: string | null;
  sex: DogSex;
  photo: Attachment | null;
};

export type LostPetReport = {
  id: string;
  reportType: LostPetReportType;
  status: LostPetReportStatus;
  petName: string | null;
  description: string;
  approximateArea: string;
  approxLat: number | null;
  approxLon: number | null;
  cityId: string;
  cityName: string;
  dog: LostPetDogPreview | null;
  createdAt: string;
  updatedAt: string;
  publishedAt: string | null;
  expiresAt: string | null;
  closedAt: string | null;
  moderatedAt: string | null;
};

export type LostPetReportPage = {
  items: LostPetReport[];
  total: number;
  limit: number;
  offset: number;
};

export type LostPetReportInput = {
  reportType: LostPetReportType;
  dogId?: string;
  petName?: string;
  description: string;
  approximateArea: string;
  approxLat?: number;
  approxLon?: number;
};

export type ModerationLostPet = {
  reportId: string;
  reportType: LostPetReportType;
  petName: string | null;
  description: string;
  approximateArea: string;
  approxLat: number | null;
  approxLon: number | null;
  cityName: string;
};

export type ModerationPlace = {
  placeId: string;
  category: PlaceCategory;
  name: string;
  address: string;
  lat: number;
  lon: number;
  description: string | null;
  visitingRules: string | null;
  phone: string | null;
  website: string | null;
  openingHours: string | null;
};

export type ModerationReview = {
  reviewId: string;
  placeId: string;
  placeName: string;
  rating: number;
  text: string;
  createdAt: string;
};

export type ModerationItem = {
  type: ModerationItemType;
  id: string;
  createdAt: string;
  place: ModerationPlace | null;
  review: ModerationReview | null;
  lostPet: ModerationLostPet | null;
  communityPost: ModerationCommunityPost | null;
};

export type ModerationQueue = {
  items: ModerationItem[];
  total: number;
  limit: number;
  offset: number;
};

export type ModerationDecision = {
  type: ModerationItemType;
  id: string;
  status: string;
  decidedAt: string;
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
  email_not_verified: "Подтвердите email — мы отправили ссылку на вашу почту.",
  invalid_verification_token:
    "Ссылка подтверждения недействительна или истекла. Запросите новое письмо.",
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
  place_not_found: "Место не найдено",
  invalid_filter: "Проверьте параметры запроса",
  forbidden: "Недостаточно прав для этого действия",
  profile_city_required: "Сначала выберите город в профиле",
  suggestion_not_found: "Предложение не найдено",
  review_not_found: "Отзыв не найден",
  review_already_exists: "Вы уже отправляли отзыв об этом месте",
  review_not_allowed: "Демо-места нельзя оценивать",
  moderation_conflict: "Решение уже принято. Обновите список.",
  lost_pet_report_not_found: "Объявление не найдено",
  report_not_active: "Объявление уже закрыто или срок действия истёк",
  post_not_found: "Публикация не найдена",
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
    return request<RegisterResponse>("/api/v1/auth/register", {
      method: "POST",
      body: JSON.stringify({ email, password }),
    });
  },

  verifyEmail(token: string) {
    return request<AuthResponse>("/api/v1/auth/verify-email", {
      method: "POST",
      body: JSON.stringify({ token }),
    });
  },

  resendVerification(email: string) {
    return request<ResendVerificationResponse>("/api/v1/auth/resend-verification", {
      method: "POST",
      body: JSON.stringify({ email }),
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

  getCities(token: string, params?: { q?: string; limit?: number }) {
    const query = new URLSearchParams();
    if (params?.q?.trim()) query.set("q", params.q.trim());
    if (params?.limit !== undefined) query.set("limit", String(params.limit));
    const suffix = query.toString() ? `?${query.toString()}` : "";
    return request<City[]>(`/api/v1/cities${suffix}`, { method: "GET" }, token);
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

  changeCity(token: string, cityId: string) {
    return request<OwnerProfile>(
      "/api/v1/me/city",
      {
        method: "PATCH",
        body: JSON.stringify({ cityId }),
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

  getPlaceCategories(token: string) {
    return request<PlaceCategory[]>("/api/v1/places/categories", { method: "GET" }, token);
  },

  searchPlaces(token: string, params: PlaceSearchParams) {
    const query = new URLSearchParams();
    query.set("lat", String(params.lat));
    query.set("lon", String(params.lon));
    if (params.radiusMeters !== undefined) {
      query.set("radiusMeters", String(params.radiusMeters));
    }
    if (params.category) query.set("category", params.category);
    if (params.q) query.set("q", params.q);
    for (const attribute of params.attributes ?? []) {
      query.append("attribute", attribute);
    }
    if (params.onlyVerified) query.set("onlyVerified", "true");
    if (params.limit !== undefined) query.set("limit", String(params.limit));
    if (params.offset !== undefined) query.set("offset", String(params.offset));
    return request<PlaceSearchResponse>(
      `/api/v1/places/nearby?${query.toString()}`,
      { method: "GET" },
      token,
    );
  },

  getPlace(token: string, placeId: string) {
    return request<PlaceDetail>(`/api/v1/places/${placeId}`, { method: "GET" }, token);
  },

  suggestPlace(token: string, input: PlaceSuggestionInput) {
    return request<PlaceSuggestion>(
      "/api/v1/places/suggestions",
      {
        method: "POST",
        body: JSON.stringify(input),
      },
      token,
    );
  },

  getMyPlaceSuggestions(token: string) {
    return request<PlaceSuggestion[]>("/api/v1/places/suggestions", { method: "GET" }, token);
  },

  getPlaceReviews(token: string, placeId: string, limit = 10, offset = 0) {
    const query = new URLSearchParams();
    query.set("limit", String(limit));
    query.set("offset", String(offset));
    return request<PlaceReviewPage>(
      `/api/v1/places/${placeId}/reviews?${query.toString()}`,
      { method: "GET" },
      token,
    );
  },

  getMyPlaceReview(token: string, placeId: string) {
    return request<PlaceReview>(
      `/api/v1/places/${placeId}/reviews/me`,
      { method: "GET" },
      token,
    );
  },

  createPlaceReview(token: string, placeId: string, input: PlaceReviewInput) {
    return request<PlaceReview>(
      `/api/v1/places/${placeId}/reviews`,
      {
        method: "POST",
        body: JSON.stringify(input),
      },
      token,
    );
  },

  getModerationQueue(
    token: string,
    params?: { type?: ModerationItemType; limit?: number; offset?: number },
  ) {
    const query = new URLSearchParams();
    if (params?.type) query.set("type", params.type);
    if (params?.limit !== undefined) query.set("limit", String(params.limit));
    if (params?.offset !== undefined) query.set("offset", String(params.offset));
    const suffix = query.toString() ? `?${query.toString()}` : "";
    return request<ModerationQueue>(
      `/api/v1/moderation/queue${suffix}`,
      { method: "GET" },
      token,
    );
  },

  decidePlaceSuggestion(
    token: string,
    suggestionId: string,
    decision: "approve" | "reject",
  ) {
    return request<ModerationDecision>(
      `/api/v1/moderation/place-suggestions/${suggestionId}/${decision}`,
      { method: "POST" },
      token,
    );
  },

  decideReview(token: string, reviewId: string, decision: "approve" | "reject") {
    return request<ModerationDecision>(
      `/api/v1/moderation/reviews/${reviewId}/${decision}`,
      { method: "POST" },
      token,
    );
  },

  decideLostPetReport(
    token: string,
    reportId: string,
    decision: "approve" | "reject",
  ) {
    return request<ModerationDecision>(
      `/api/v1/moderation/lost-pet-reports/${reportId}/${decision}`,
      { method: "POST" },
      token,
    );
  },

  createLostPetReport(token: string, input: LostPetReportInput) {
    return request<LostPetReport>(
      "/api/v1/lost-pet-reports",
      {
        method: "POST",
        body: JSON.stringify(input),
      },
      token,
    );
  },

  getLostPetReports(
    token: string,
    params?: { type?: LostPetReportType; limit?: number; offset?: number },
  ) {
    const query = new URLSearchParams();
    if (params?.type) query.set("type", params.type);
    if (params?.limit !== undefined) query.set("limit", String(params.limit));
    if (params?.offset !== undefined) query.set("offset", String(params.offset));
    const suffix = query.toString() ? `?${query.toString()}` : "";
    return request<LostPetReportPage>(
      `/api/v1/lost-pet-reports${suffix}`,
      { method: "GET" },
      token,
    );
  },

  getMyLostPetReports(token: string) {
    return request<LostPetReport[]>("/api/v1/lost-pet-reports/mine", { method: "GET" }, token);
  },

  getLostPetReport(token: string, reportId: string) {
    return request<LostPetReport>(
      `/api/v1/lost-pet-reports/${reportId}`,
      { method: "GET" },
      token,
    );
  },

  closeLostPetReport(token: string, reportId: string) {
    return request<LostPetReport>(
      `/api/v1/lost-pet-reports/${reportId}/close`,
      { method: "POST" },
      token,
    );
  },

  decideCommunityPost(
    token: string,
    postId: string,
    decision: "approve" | "reject",
  ) {
    return request<ModerationDecision>(
      `/api/v1/moderation/community-posts/${postId}/${decision}`,
      { method: "POST" },
      token,
    );
  },

  createCommunityPost(token: string, input: CommunityPostInput) {
    return request<CommunityPost>(
      "/api/v1/community/posts",
      {
        method: "POST",
        body: JSON.stringify(input),
      },
      token,
    );
  },

  getCommunityPosts(token: string, params?: { limit?: number; offset?: number }) {
    const query = new URLSearchParams();
    if (params?.limit !== undefined) query.set("limit", String(params.limit));
    if (params?.offset !== undefined) query.set("offset", String(params.offset));
    const suffix = query.toString() ? `?${query.toString()}` : "";
    return request<CommunityPostPage>(
      `/api/v1/community/posts${suffix}`,
      { method: "GET" },
      token,
    );
  },

  getMyCommunityPosts(token: string) {
    return request<CommunityPost[]>("/api/v1/community/posts/mine", { method: "GET" }, token);
  },

  deleteCommunityPost(token: string, postId: string) {
    return request<void>(`/api/v1/community/posts/${postId}`, { method: "DELETE" }, token);
  },
};
