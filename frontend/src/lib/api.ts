export type UserRole = "USER" | "MODERATOR" | "ADMIN";

export type HouseholdRole = "OWNER" | "FAMILY_ADMIN" | "MEMBER";
export type HouseholdAssignableRole = "FAMILY_ADMIN" | "MEMBER";
export type HouseholdInvitationStatus =
  | "PENDING"
  | "ACCEPTED"
  | "DECLINED"
  | "REVOKED"
  | "EXPIRED";

export type HouseholdMember = {
  userId: string;
  email: string;
  role: HouseholdAssignableRole;
  joinedAt: string;
};

export type HouseholdInvitation = {
  id: string;
  email: string;
  role: HouseholdAssignableRole;
  status: HouseholdInvitationStatus;
  createdAt: string;
  expiresAt: string;
  respondedAt: string | null;
};

export type SharedHousehold = {
  ownerId: string;
  ownerEmail: string;
  role: HouseholdAssignableRole;
  joinedAt: string;
};

export type HouseholdOverview = {
  members: HouseholdMember[];
  invitations: HouseholdInvitation[];
  sharedWithMe: SharedHousehold[];
};

export type NotificationTopicPreference = {
  email: boolean;
  push: boolean;
};

export type NotificationPreferences = {
  reminders: NotificationTopicPreference;
  lostPets: NotificationTopicPreference;
  moderation: NotificationTopicPreference;
  community: NotificationTopicPreference;
};

export type NotificationSettings = NotificationPreferences & {
  push: {
    configured: boolean;
    vapidPublicKey: string | null;
    subscriptions: number;
  };
};

export type PushSubscriptionInput = {
  endpoint: string;
  p256dh: string;
  auth: string;
};

export type PushSubscriptionResult = {
  id: string;
  createdAt: string;
  updatedAt: string;
};

export type HouseholdInvitationPreview = {
  ownerEmail: string;
  role: HouseholdAssignableRole;
  status: HouseholdInvitationStatus;
  expiresAt: string;
};

export type City = {
  id: string;
  name: string;
  region: string | null;
  countryCode: string;
  timeZone: string;
  demo: boolean;
  isLaunchCity?: boolean;
  centerLat: number | null;
  centerLon: number | null;
};

export type TrustSource = "MANUAL" | "PHONE_EMAIL" | "ROLE";

export type TelegramPhoneStartResponse = {
  status: string;
  botUsername: string;
  deepLink: string;
  expiresAt: string;
};

export type TelegramPhoneStatus = "NONE" | "PENDING" | "EXPIRED" | "FAILED" | "VERIFIED";

export type TelegramPhoneStatusResponse = {
  status: TelegramPhoneStatus;
  phone: string | null;
  phoneVerified: boolean;
  trustedPublisher: boolean;
  trustedSource: TrustSource | null;
  expiresAt: string | null;
  errorCode: string | null;
};

export type OwnerProfile = {
  id: string;
  email: string;
  username: string;
  displayName: string | null;
  bio: string | null;
  avatar: ProfileAvatar | null;
  city: City | null;
  locale: string;
  onboardingCompleted: boolean;
  role: UserRole;
  emailVerified: boolean;
  phone: string | null;
  phoneVerified: boolean;
  trustedPublisher: boolean;
  trustedSource: TrustSource | null;
};

export type ProfileAvatar = {
  mimeType: string;
  sizeBytes: number;
  createdAt: string;
  downloadUrl: string;
  downloadUrlExpiresAt: string;
};

export type AuthorSummary = {
  username: string;
  displayName: string | null;
  avatarUrl: string | null;
  avatarUrlExpiresAt: string | null;
  trustedPublisher: boolean;
};

export type CommunityFeedSource = "FOLLOWING" | "CITY_RECOMMENDED" | "CITY" | "PROMOTED";

export type PublicAuthorProfile = {
  username: string;
  displayName: string | null;
  bio: string | null;
  trustedPublisher: boolean;
  avatar: ProfileAvatar | null;
  postsCount: number;
  followersCount: number;
  followingCount: number;
  following: boolean;
  self: boolean;
};

export type AuthorListEntry = {
  author: AuthorSummary;
  following: boolean;
  self: boolean;
};

export type AuthorListPage = {
  items: AuthorListEntry[];
  total: number;
  limit: number;
  offset: number;
};

export type AuthorFollowState = {
  following: boolean;
  followersCount: number;
  followingCount: number;
};

export type AuthorProfileUpdateInput = {
  username: string;
  displayName?: string;
  bio?: string;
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

export type GeocodeResult = {
  displayName: string;
  lat: number;
  lon: number;
};

export type GeocodeSearchResponse = {
  results: GeocodeResult[];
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
  coatColor?: string | null;
  distinctiveFeatures?: string | null;
  microchip?: string | null;
  publicContact?: string | null;
  showBreed?: boolean;
  showSex?: boolean;
  showAge?: boolean;
  showPhoto?: boolean;
  showColor?: boolean;
  showFeatures?: boolean;
  showContact?: boolean;
  publicProfile: boolean;
  photo: Attachment | null;
  createdAt: string;
  updatedAt: string;
  accessRole: HouseholdRole;
};

export type DogPassportInput = {
  coatColor?: string | null;
  distinctiveFeatures?: string | null;
  microchip?: string | null;
  publicContact?: string | null;
  showBreed?: boolean;
  showSex?: boolean;
  showAge?: boolean;
  showPhoto?: boolean;
  showColor?: boolean;
  showFeatures?: boolean;
  showContact?: boolean;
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
  sex: DogSex | null;
  ageMonths: number | null;
  coatColor?: string | null;
  distinctiveFeatures?: string | null;
  contact?: string | null;
  photo: Attachment | null;
  author?: AuthorSummary | null;
};

export type PublicDogPage = {
  items: PublicDogProfile[];
  total: number;
  limit: number;
  offset: number;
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
  clinicName: string | null;
  vetName: string | null;
  visitReason: string | null;
  recommendations: string | null;
  costRub: number | null;
  vaccineName: string | null;
  nextDueDate: string | null;
  attachment: Attachment | null;
  createdAt: string;
};

export type HealthEventInput = {
  type: HealthEventType;
  eventDate: string;
  notes?: string | null;
  weightKg?: number | null;
  attachmentId?: string | null;
  clinicName?: string | null;
  vetName?: string | null;
  visitReason?: string | null;
  recommendations?: string | null;
  costRub?: number | null;
  vaccineName?: string | null;
  nextDueDate?: string | null;
};

export type GalleryPhoto = {
  id: string;
  dogId: string;
  attachmentId: string;
  caption: string | null;
  capturedOn: string;
  createdAt: string;
  mimeType: string;
  sizeBytes: number;
  downloadUrl: string;
  downloadUrlExpiresAt: string;
};

export type MedicalAlertKind = "ALLERGY" | "CONTRAINDICATION";

export type MedicalAlertSeverity = "MILD" | "MODERATE" | "SEVERE" | "UNKNOWN";

export type MedicalAlert = {
  id: string;
  dogId: string;
  kind: MedicalAlertKind;
  title: string;
  details: string | null;
  severity: MedicalAlertSeverity;
  createdAt: string;
};

export type MedicalAlertInput = {
  kind: MedicalAlertKind;
  title: string;
  details?: string | null;
  severity?: MedicalAlertSeverity;
};

export type ReminderRecurrence =
  | "NONE"
  | "DAILY"
  | "WEEKLY"
  | "MONTHLY"
  | "YEARLY";

export type ReminderStatus = "ACTIVE" | "COMPLETED";

export type ReminderCategory =
  | "CARE"
  | "VACCINATION"
  | "TREATMENT"
  | "MEDICATION"
  | "GROOMING"
  | "WALK"
  | "FEEDING"
  | "OTHER";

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
  category: ReminderCategory;
  details: string | null;
  assigneeUserId: string | null;
  assigneeEmail: string | null;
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
  category?: ReminderCategory;
  details?: string | null;
  assigneeUserId?: string | null;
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
  sourceReference: string | null;
  sourceName: string | null;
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
  rejectionReason: string | null;
  rejectionComment: string | null;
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

export type PlaceImportInput = {
  sourceName: string;
  sourceReference: string;
  places: PlaceSuggestionInput[];
};

export type PlaceImportResult = {
  created: number;
  skipped: number;
  suggestionIds: string[];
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
  rejectionReason: string | null;
  rejectionComment: string | null;
  author?: AuthorSummary | null;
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

export type PlaceComment = {
  id: string;
  placeId: string;
  body: string;
  moderationStatus: ReviewModerationStatus;
  createdAt: string;
  updatedAt: string;
  publishedAt: string | null;
  moderatedAt: string | null;
  rejectionReason: string | null;
  rejectionComment: string | null;
  autoPublished: boolean;
  author?: AuthorSummary | null;
};

export type PlaceCommentPage = {
  items: PlaceComment[];
  total: number;
  limit: number;
  offset: number;
};

export type PlacePhotoStatus = "NEEDS_REVIEW" | "PUBLISHED" | "REJECTED";

export type PlacePhoto = {
  id: string;
  placeId: string;
  mimeType: string;
  sizeBytes: number;
  downloadUrl: string;
  downloadUrlExpiresAt: string;
  moderationStatus: PlacePhotoStatus;
  createdAt: string;
  updatedAt: string;
  publishedAt: string | null;
  moderatedAt: string | null;
  rejectionReason: ModerationRejectionReason | null;
  rejectionComment: string | null;
};

export type PlacePhotoPage = {
  items: PlacePhoto[];
  total: number;
  limit: number;
  offset: number;
};

export type ModerationItemType =
  | "PLACE_SUGGESTION"
  | "PLACE_REVIEW"
  | "PLACE_COMMENT"
  | "PLACE_PHOTO"
  | "LOST_PET_REPORT"
  | "COMMUNITY_POST"
  | "COMMUNITY_COMMENT";

export type ReactionType = "SUPPORT" | "PAW";

export type ReactionTargetType = "COMMUNITY_POST" | "COMMUNITY_COMMENT";

export type ReactionSummary = {
  targetId: string;
  targetType: ReactionTargetType;
  counts: Record<ReactionType, number>;
  total: number;
  myReaction: ReactionType | null;
};

export type CommunityPostStatus = "NEEDS_REVIEW" | "PUBLISHED" | "REJECTED";

export type CommunityPost = {
  id: string;
  body: string;
  photos: Attachment[];
  author?: AuthorSummary | null;
  feedSource?: CommunityFeedSource | null;
  cityId: string;
  cityName: string;
  status: CommunityPostStatus;
  createdAt: string;
  updatedAt: string;
  publishedAt: string | null;
  moderatedAt: string | null;
  rejectionReason: string | null;
  rejectionComment: string | null;
  reactions?: ReactionSummary;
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

export type CommunityCommentStatus = "NEEDS_REVIEW" | "PUBLISHED" | "REJECTED";

export type CommunityComment = {
  id: string;
  postId: string;
  body: string;
  photos?: Attachment[];
  author?: AuthorSummary | null;
  status: CommunityCommentStatus;
  createdAt: string;
  updatedAt: string;
  publishedAt: string | null;
  moderatedAt: string | null;
  rejectionReason: string | null;
  rejectionComment: string | null;
  autoPublished: boolean;
  reactions?: ReactionSummary;
};

export type CommunityCommentPage = {
  items: CommunityComment[];
  total: number;
  limit: number;
  offset: number;
};

export type BlockTargetType =
  | "COMMUNITY_POST"
  | "COMMUNITY_COMMENT"
  | "LOST_PET_REPORT"
  | "PLACE_REVIEW"
  | "PLACE_COMMENT"
  | "PUBLIC_DOG_CARD";

export type BlockedAuthor = {
  id: string;
  targetType: BlockTargetType;
  createdAt: string;
};

export type BlockInput = {
  targetType: BlockTargetType;
  targetId: string;
};

export type ModerationCommunityPost = {
  postId: string;
  body: string;
  cityName: string;
  photos: Attachment[];
};

export type ModerationComment = {
  commentId: string;
  postId: string;
  postPreview: string;
  body: string;
  photos?: Attachment[];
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
  eventAt: string | null;
  contact: string | null;
  cityId: string;
  cityName: string;
  dog: LostPetDogPreview | null;
  photo: Attachment | null;
  author?: AuthorSummary | null;
  createdAt: string;
  updatedAt: string;
  publishedAt: string | null;
  expiresAt: string | null;
  closedAt: string | null;
  extendedAt: string | null;
  moderatedAt: string | null;
  rejectionReason: string | null;
  rejectionComment: string | null;
  autoPublished: boolean;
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
  eventAt: string;
  contact: string;
};

export type ModerationLostPet = {
  reportId: string;
  reportType: LostPetReportType;
  petName: string | null;
  description: string;
  approximateArea: string;
  approxLat: number | null;
  approxLon: number | null;
  eventAt: string | null;
  contact: string | null;
  cityName: string;
  photo: Attachment | null;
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
  sourceName: string | null;
  sourceReference: string | null;
};

export type ModerationReview = {
  reviewId: string;
  placeId: string;
  placeName: string;
  rating: number;
  text: string;
  createdAt: string;
};

export type ModerationPlaceComment = {
  commentId: string;
  placeId: string;
  placeName: string;
  body: string;
};

export type ModerationPlacePhoto = {
  photoId: string;
  placeId: string;
  placeName: string;
  photo: PlacePhoto;
};

export type ModerationItem = {
  type: ModerationItemType;
  id: string;
  createdAt: string;
  place: ModerationPlace | null;
  review: ModerationReview | null;
  lostPet: ModerationLostPet | null;
  communityPost: ModerationCommunityPost | null;
  communityComment: ModerationComment | null;
  placeComment: ModerationPlaceComment | null;
  placePhoto: ModerationPlacePhoto | null;
  slaDueAt: string | null;
  overdue: boolean;
};

export type ModerationRejectionReason =
  | "SPAM"
  | "OFF_TOPIC"
  | "INACCURATE"
  | "PERSONAL_DATA"
  | "OFFENSIVE"
  | "DUPLICATE"
  | "OTHER";

export type ModerationRejectInput = {
  reason: ModerationRejectionReason;
  comment?: string;
};

export type ReportTargetType =
  | "PLACE_REVIEW"
  | "PLACE_COMMENT"
  | "LOST_PET_REPORT"
  | "COMMUNITY_POST"
  | "COMMUNITY_COMMENT"
  | "PUBLIC_DOG_CARD";

export type ReportReason =
  | "SPAM"
  | "OFF_TOPIC"
  | "INACCURATE"
  | "PERSONAL_DATA"
  | "OFFENSIVE"
  | "OTHER";

export type ReportStatus = "OPEN" | "RESOLVED" | "DISMISSED";

export type ReportInput = {
  targetType: ReportTargetType;
  targetId: string;
  reason: ReportReason;
  comment?: string;
};

export type ReportResponse = {
  id: string;
  targetType: ReportTargetType;
  targetId: string;
  reason: ReportReason;
  comment: string | null;
  status: ReportStatus;
  createdAt: string;
};

export type AppealTargetType = ModerationItemType;

export type AppealStatus = "SUBMITTED" | "UPHELD" | "OVERTURNED";

export type Appeal = {
  id: string;
  targetType: AppealTargetType;
  targetId: string;
  status: AppealStatus;
  text: string;
  createdAt: string;
  decidedAt: string | null;
  decisionNote: string | null;
};

export type AppealInput = {
  targetType: AppealTargetType;
  targetId: string;
  text: string;
};

export type AdminOverview = {
  pendingPublications: number;
  overduePublications: number;
  openReports: number;
  submittedAppeals: number;
  blockedUsers: number;
  quarantinedFiles: number;
};

export type LaunchReadinessStatus = "PASS" | "WARN" | "FAIL";

export type LaunchReadinessCheck = {
  id: string;
  status: LaunchReadinessStatus;
  title: string;
  detail: string;
};

export type LaunchReadiness = {
  ready: boolean;
  profile: string;
  passed: number;
  warnings: number;
  failed: number;
  checks: LaunchReadinessCheck[];
};

export type QuarantineStatus = "QUARANTINED" | "PURGED";

export type AdminQuarantineItem = {
  id: string;
  ownerId: string;
  ownerEmail: string;
  dogId: string | null;
  lostPetReportId: string | null;
  mimeType: string;
  sizeBytes: number;
  signature: string | null;
  status: QuarantineStatus;
  createdAt: string;
  purgedAt: string | null;
  purgedByEmail: string | null;
};

export type QuarantinePurgeResponse = {
  id: string;
  status: QuarantineStatus;
  purgedAt: string;
};

export type AdminPublicationState = "PENDING" | "PUBLISHED" | "REJECTED";

export type AdminPublicationItem = {
  id: string;
  type: ModerationItemType;
  state: AdminPublicationState;
  status: string;
  title: string;
  preview: string;
  authorEmail: string;
  createdAt: string;
  moderatedAt: string | null;
  publishedAt: string | null;
  rejectionReason: ModerationRejectionReason | null;
  rejectionComment: string | null;
  slaDueAt: string | null;
  overdue: boolean;
};

export type AdminAppealItem = {
  id: string;
  targetType: AppealTargetType;
  targetId: string;
  targetTitle: string | null;
  targetPreview: string | null;
  appellantId: string;
  appellantEmail: string;
  status: AppealStatus;
  text: string;
  createdAt: string;
  decidedAt: string | null;
  decidedByEmail: string | null;
  decisionNote: string | null;
};

export type AdminReportItem = {
  id: string;
  targetType: ReportTargetType;
  targetId: string;
  targetTitle: string | null;
  targetPreview: string | null;
  targetAuthorEmail: string | null;
  reporterId: string;
  reporterEmail: string;
  reason: ReportReason;
  comment: string | null;
  status: ReportStatus;
  createdAt: string;
  resolvedAt: string | null;
  resolvedByEmail: string | null;
  resolutionNote: string | null;
};

export type AdminUserItem = {
  id: string;
  email: string;
  role: UserRole;
  enabled: boolean;
  emailVerified: boolean;
  createdAt: string;
  blockedAt: string | null;
  blockedByEmail: string | null;
  blockReason: string | null;
  phoneVerified: boolean;
  trustedPublisher: boolean;
  trustedSource: TrustSource | null;
  trustedAt: string | null;
};

export type AdminAuditItem = {
  id: string;
  actorId: string;
  actorEmail: string;
  actorRole: UserRole;
  action: string;
  targetType: string;
  targetId: string;
  targetEmail: string | null;
  details: string | null;
  createdAt: string;
};

export type AdminPage<T> = {
  items: T[];
  total: number;
  limit: number;
  offset: number;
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
  account_blocked: "Аккаунт заблокирован администратором. Обратитесь в поддержку.",
  rate_limited: "Слишком много запросов. Попробуйте чуть позже.",
  city_required: "Выберите город, чтобы смотреть публичную ленту.",
  geocoding_unavailable:
    "Поиск по адресу временно недоступен. Попробуйте позже или выберите точку на карте.",
  invalid_password: "Неверный пароль. Введите текущий пароль аккаунта.",
  password_unchanged: "Новый пароль должен отличаться от текущего.",
  confirmation_mismatch: "Для подтверждения введите слово УДАЛИТЬ заглавными буквами.",
  account_not_found: "Аккаунт не найден или уже удалён.",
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
  invalid_file: "Файл повреждён или имеет неверную структуру.",
  file_infected: "Файл не прошёл проверку безопасности. Загрузите другой файл.",
  file_scan_unavailable: "Проверка файлов временно недоступна. Попробуйте позже.",
  attachment_not_found: "Вложение не найдено",
  attachment_already_used: "Это вложение уже прикреплено к другой записи",
  reminder_not_found: "Напоминание не найдено",
  reminder_not_active: "Напоминание уже выполнено",
  reminder_in_past: "Выберите время в будущем",
  place_not_found: "Место не найдено",
  invalid_filter: "Проверьте параметры запроса",
  forbidden: "Недостаточно прав для этого действия",
  place_import_unavailable:
    "Пилотный город для импорта мест не настроен. Проверьте миграции и повторите позже.",
  profile_city_required: "Сначала выберите город в профиле",
  suggestion_not_found: "Предложение не найдено",
  review_not_found: "Отзыв не найден",
  review_already_exists: "Вы уже отправляли отзыв об этом месте",
  review_not_allowed: "Демо-места нельзя оценивать",
  moderation_conflict: "Решение уже принято. Обновите список.",
  appeal_target_not_found: "Публикация для апелляции не найдена.",
  appeal_not_allowed: "Апелляция доступна только для отклонённой публикации.",
  appeal_window_expired: "Срок подачи апелляции истёк.",
  appeal_already_exists: "Апелляция на эту публикацию уже подана.",
  appeal_not_found: "Апелляция не найдена.",
  appeal_conflict: "Апелляция уже рассмотрена или публикация недоступна.",
  report_target_not_found: "Публикация для жалобы не найдена или ещё не опубликована.",
  report_own_content: "Нельзя пожаловаться на собственную публикацию.",
  report_already_exists: "Вы уже отправляли жалобу на эту публикацию.",
  report_not_found: "Жалоба не найдена.",
  report_conflict: "Жалоба уже закрыта. Обновите список.",
  user_not_found: "Пользователь не найден.",
  admin_conflict: "Действие недоступно для этого аккаунта или уже выполнено.",
  quarantine_file_not_found: "Файл в карантине не найден.",
  quarantine_conflict: "Файл уже удалён из карантина.",
  method_not_allowed: "Действие не поддерживается.",
  invitation_conflict: "Приглашение уже обработано или отозвано.",
  invitation_not_found: "Приглашение не найдено или ссылка недействительна.",
  invitation_email_mismatch:
    "Приглашение выдано на другой email. Войдите под приглашённым email.",
  invitation_expired:
    "Срок действия приглашения истёк. Попросите владельца отправить новое.",
  household_conflict: "Приглашение уже отправлено или пользователь уже в семье.",
  household_member_not_found: "Участник семьи не найден.",
  push_unavailable:
    "Push-уведомления пока не настроены на сервере. Email продолжает работать.",
  invalid_push_subscription:
    "Не удалось сохранить push-подписку. Проверьте разрешение браузера и попробуйте снова.",
  push_subscription_limit:
    "Достигнут лимит push-подписок (10). Удалите лишние устройства.",
  lost_pet_report_not_found: "Объявление не найдено",
  report_not_active: "Объявление уже закрыто или срок действия истёк",
  report_already_extended:
    "Объявление уже продлевалось — повторное продление недоступно.",
  report_photo_locked:
    "Фото можно загрузить или изменить только пока объявление на модерации.",
  report_photo_not_allowed:
    "В объявлении с профилем собаки используется фото из её профиля.",
  post_not_found: "Публикация не найдена",
  profile_not_found: "Профиль не найден или недоступен.",
  username_taken: "Этот @username уже занят. Выберите другой.",
  follow_self: "Нельзя подписаться на себя.",
  post_photo_not_allowed:
    "Фото можно добавлять только к публикации на модерации или к сразу опубликованной публикации доверенного автора.",
  post_photo_limit_reached: "К публикации можно добавить не больше 4 фото.",
  photo_not_found: "Фото не найдено или уже удалено.",
  comment_not_found: "Комментарий не найден или уже удалён.",
  comment_not_allowed: "Демо-места нельзя комментировать.",
  invalid_phone: "Укажите корректный номер телефона, например +7 999 123-45-67.",
  phone_code_invalid: "Неверный или истёкший код подтверждения. Запросите новый код.",
  phone_already_used: "Этот номер уже подтверждён другим аккаунтом.",
  telegram_unavailable:
    "Подтверждение через Telegram временно недоступно. Попробуйте позже.",
  phone_test_mode_disabled:
    "Тестовый режим подтверждения по почте отключён. Используйте Telegram.",
  block_target_not_found:
    "Публикация для блокировки не найдена или ещё не опубликована.",
  block_own_content: "Нельзя заблокировать самого себя.",
  block_already_exists: "Вы уже заблокировали этого автора.",
  block_not_found: "Блокировка не найдена или уже снята.",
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

  forgotPassword(email: string) {
    return request<{ status: string }>("/api/v1/auth/forgot-password", {
      method: "POST",
      body: JSON.stringify({ email }),
    });
  },

  resetPassword(token: string, newPassword: string) {
    return request<void>("/api/v1/auth/reset-password", {
      method: "POST",
      body: JSON.stringify({ token, newPassword }),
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

  async downloadAccountExport(token: string): Promise<{ blob: Blob; filename: string }> {
    let response: Response;
    try {
      response = await fetch(`${API_BASE}/api/v1/me/export`, {
        method: "GET",
        headers: { Authorization: `Bearer ${token}` },
      });
    } catch {
      throw new ApiError(0, "network_error", "Не удалось связаться с сервером.");
    }
    if (!response.ok) {
      throw await toApiError(response);
    }
    const disposition = response.headers.get("Content-Disposition") ?? "";
    const match = /filename\*?=(?:UTF-8''|")?([^";]+)"?/i.exec(disposition);
    const rawName = match?.[1]?.trim() || "doghood-export.json";
    const filename = rawName.replace(/[^a-zA-Z0-9._-]/g, "_") || "doghood-export.json";
    return { blob: await response.blob(), filename };
  },

  deleteAccount(token: string, password: string, confirmation: string) {
    return request<void>(
      "/api/v1/me/delete",
      {
        method: "POST",
        body: JSON.stringify({ password, confirmation }),
      },
      token,
    );
  },

  changePassword(token: string, input: { currentPassword: string; newPassword: string }) {
    return request<void>(
      "/api/v1/me/password",
      {
        method: "PATCH",
        body: JSON.stringify(input),
      },
      token,
    );
  },

  getNotificationSettings(token: string) {
    return request<NotificationSettings>("/api/v1/notifications/settings", { method: "GET" }, token);
  },

  updateNotificationPreferences(token: string, preferences: NotificationPreferences) {
    return request<NotificationSettings>(
      "/api/v1/notifications/preferences",
      {
        method: "PATCH",
        body: JSON.stringify(preferences),
      },
      token,
    );
  },

  subscribePush(token: string, subscription: PushSubscriptionInput) {
    return request<PushSubscriptionResult>(
      "/api/v1/notifications/push/subscriptions",
      {
        method: "POST",
        body: JSON.stringify(subscription),
      },
      token,
    );
  },

  unsubscribePush(token: string, endpoint?: string) {
    return request<void>(
      "/api/v1/notifications/push/subscriptions",
      {
        method: "DELETE",
        body: JSON.stringify(endpoint ? { endpoint } : {}),
      },
      token,
    );
  },

  getHousehold(token: string) {
    return request<HouseholdOverview>("/api/v1/household", { method: "GET" }, token);
  },

  inviteHouseholdMember(token: string, email: string, role: HouseholdAssignableRole) {
    return request<HouseholdInvitation>(
      "/api/v1/household/invitations",
      {
        method: "POST",
        body: JSON.stringify({ email, role }),
      },
      token,
    );
  },

  revokeHouseholdInvitation(token: string, invitationId: string) {
    return request<void>(
      `/api/v1/household/invitations/${invitationId}`,
      { method: "DELETE" },
      token,
    );
  },

  getHouseholdInvitationPreview(token: string, inviteToken: string) {
    return request<HouseholdInvitationPreview>(
      `/api/v1/household/invitations/${encodeURIComponent(inviteToken)}`,
      { method: "GET" },
      token,
    );
  },

  acceptHouseholdInvitation(token: string, inviteToken: string) {
    return request<SharedHousehold>(
      `/api/v1/household/invitations/${encodeURIComponent(inviteToken)}/accept`,
      { method: "POST" },
      token,
    );
  },

  declineHouseholdInvitation(token: string, inviteToken: string) {
    return request<void>(
      `/api/v1/household/invitations/${encodeURIComponent(inviteToken)}/decline`,
      { method: "POST" },
      token,
    );
  },

  changeHouseholdMemberRole(
    token: string,
    memberUserId: string,
    role: HouseholdAssignableRole,
  ) {
    return request<HouseholdMember>(
      `/api/v1/household/members/${memberUserId}`,
      {
        method: "PATCH",
        body: JSON.stringify({ role }),
      },
      token,
    );
  },

  removeHouseholdMember(token: string, memberUserId: string) {
    return request<void>(
      `/api/v1/household/members/${memberUserId}`,
      { method: "DELETE" },
      token,
    );
  },

  getCities(token?: string | null, params?: { q?: string; limit?: number }) {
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

  updateDogPassport(token: string, dogId: string, input: DogPassportInput) {
    return request<DogProfile>(
      `/api/v1/dogs/${dogId}/passport`,
      {
        method: "PATCH",
        body: JSON.stringify(input),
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

  getGalleryPhotos(token: string, dogId: string) {
    return request<GalleryPhoto[]>(
      `/api/v1/dogs/${dogId}/gallery`,
      { method: "GET" },
      token,
    );
  },

  uploadGalleryPhoto(
    token: string,
    dogId: string,
    file: File,
    caption: string,
    capturedOn: string,
  ) {
    const form = uploadForm(file);
    if (caption.trim()) form.append("caption", caption.trim());
    if (capturedOn) form.append("capturedOn", capturedOn);
    return request<GalleryPhoto>(
      `/api/v1/dogs/${dogId}/gallery`,
      { method: "POST", body: form },
      token,
    );
  },

  deleteGalleryPhoto(token: string, dogId: string, photoId: string) {
    return request<void>(
      `/api/v1/dogs/${dogId}/gallery/${photoId}`,
      { method: "DELETE" },
      token,
    );
  },

  getPublicDog(token: string | null | undefined, dogId: string) {
    return request<PublicDogProfile>(`/api/v1/public/dogs/${dogId}`, { method: "GET" }, token);
  },

  searchPublicDogs(
    token: string | null | undefined,
    params: {
      cityId?: string;
      q?: string;
      sex?: DogSex;
      limit?: number;
      offset?: number;
    },
  ) {
    const query = new URLSearchParams();
    if (params.cityId) query.set("cityId", params.cityId);
    if (params.q) query.set("q", params.q);
    if (params.sex) query.set("sex", params.sex);
    if (params.limit !== undefined) query.set("limit", String(params.limit));
    if (params.offset !== undefined) query.set("offset", String(params.offset));
    return request<PublicDogPage>(
      `/api/v1/public/dogs?${query.toString()}`,
      { method: "GET" },
      token,
    );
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

  getMedicalAlerts(token: string, dogId: string) {
    return request<MedicalAlert[]>(
      `/api/v1/dogs/${dogId}/medical-alerts`,
      { method: "GET" },
      token,
    );
  },

  createMedicalAlert(token: string, dogId: string, input: MedicalAlertInput) {
    return request<MedicalAlert>(
      `/api/v1/dogs/${dogId}/medical-alerts`,
      {
        method: "POST",
        body: JSON.stringify(input),
      },
      token,
    );
  },

  deleteMedicalAlert(token: string, dogId: string, alertId: string) {
    return request<void>(
      `/api/v1/dogs/${dogId}/medical-alerts/${alertId}`,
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

  getPlaceCategories(token?: string | null) {
    return request<PlaceCategory[]>("/api/v1/places/categories", { method: "GET" }, token);
  },

  searchPlaces(token: string | null | undefined, params: PlaceSearchParams) {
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

  searchAddress(token: string | null | undefined, params: { q: string; cityId?: string }) {
    const query = new URLSearchParams();
    query.set("q", params.q);
    if (params.cityId) query.set("cityId", params.cityId);
    return request<GeocodeSearchResponse>(
      `/api/v1/geo/search?${query.toString()}`,
      { method: "GET" },
      token,
    );
  },

  getPlace(token: string | null | undefined, placeId: string) {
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

  getPlaceReviews(token: string | null | undefined, placeId: string, limit = 10, offset = 0) {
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

  getPlacePhotos(token: string | null | undefined, placeId: string, limit = 12, offset = 0) {
    const query = new URLSearchParams();
    query.set("limit", String(limit));
    query.set("offset", String(offset));
    return request<PlacePhotoPage>(
      `/api/v1/places/${placeId}/photos?${query.toString()}`,
      { method: "GET" },
      token,
    );
  },

  getMyPlacePhotos(token: string, placeId: string) {
    return request<PlacePhoto[]>(`/api/v1/places/${placeId}/photos/mine`, { method: "GET" }, token);
  },

  uploadPlacePhoto(token: string, placeId: string, file: File) {
    return request<PlacePhoto>(
      `/api/v1/places/${placeId}/photos`,
      {
        method: "POST",
        body: uploadForm(file),
      },
      token,
    );
  },

  deletePlacePhoto(token: string, placeId: string, photoId: string) {
    return request<void>(`/api/v1/places/${placeId}/photos/${photoId}`, { method: "DELETE" }, token);
  },

  getPlaceComments(
    token: string | null | undefined,
    placeId: string,
    limit = 10,
    offset = 0,
  ) {
    const query = new URLSearchParams();
    query.set("limit", String(limit));
    query.set("offset", String(offset));
    return request<PlaceCommentPage>(
      `/api/v1/places/${placeId}/comments?${query.toString()}`,
      { method: "GET" },
      token,
    );
  },

  getMyPlaceComments(token: string, placeId: string) {
    return request<PlaceComment[]>(
      `/api/v1/places/${placeId}/comments/mine`,
      { method: "GET" },
      token,
    );
  },

  createPlaceComment(token: string, placeId: string, body: string) {
    return request<PlaceComment>(
      `/api/v1/places/${placeId}/comments`,
      {
        method: "POST",
        body: JSON.stringify({ body }),
      },
      token,
    );
  },

  deletePlaceComment(token: string, commentId: string) {
    return request<void>(`/api/v1/places/comments/${commentId}`, { method: "DELETE" }, token);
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
    rejectInput?: ModerationRejectInput,
  ) {
    return request<ModerationDecision>(
      `/api/v1/moderation/place-suggestions/${suggestionId}/${decision}`,
      rejectInput
        ? { method: "POST", body: JSON.stringify(rejectInput) }
        : { method: "POST" },
      token,
    );
  },

  decideReview(
    token: string,
    reviewId: string,
    decision: "approve" | "reject",
    rejectInput?: ModerationRejectInput,
  ) {
    return request<ModerationDecision>(
      `/api/v1/moderation/reviews/${reviewId}/${decision}`,
      rejectInput
        ? { method: "POST", body: JSON.stringify(rejectInput) }
        : { method: "POST" },
      token,
    );
  },

  decidePlaceComment(
    token: string,
    commentId: string,
    decision: "approve" | "reject",
    rejectInput?: ModerationRejectInput,
  ) {
    return request<ModerationDecision>(
      `/api/v1/moderation/place-comments/${commentId}/${decision}`,
      rejectInput
        ? { method: "POST", body: JSON.stringify(rejectInput) }
        : { method: "POST" },
      token,
    );
  },

  decideLostPetReport(
    token: string,
    reportId: string,
    decision: "approve" | "reject",
    rejectInput?: ModerationRejectInput,
  ) {
    return request<ModerationDecision>(
      `/api/v1/moderation/lost-pet-reports/${reportId}/${decision}`,
      rejectInput
        ? { method: "POST", body: JSON.stringify(rejectInput) }
        : { method: "POST" },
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
    token?: string | null,
    params?: { type?: LostPetReportType; cityId?: string; q?: string; limit?: number; offset?: number },
  ) {
    const query = new URLSearchParams();
    if (params?.type) query.set("type", params.type);
    if (params?.cityId) query.set("cityId", params.cityId);
    if (params?.q) query.set("q", params.q);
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

  getLostPetReport(token: string | null | undefined, reportId: string) {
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

  extendLostPetReport(token: string, reportId: string) {
    return request<LostPetReport>(
      `/api/v1/lost-pet-reports/${reportId}/extend`,
      { method: "POST" },
      token,
    );
  },

  uploadLostPetReportPhoto(token: string, reportId: string, file: File) {
    return request<LostPetReport>(
      `/api/v1/lost-pet-reports/${reportId}/photo`,
      {
        method: "PUT",
        body: uploadForm(file),
      },
      token,
    );
  },

  deleteLostPetReportPhoto(token: string, reportId: string) {
    return request<void>(
      `/api/v1/lost-pet-reports/${reportId}/photo`,
      { method: "DELETE" },
      token,
    );
  },

  decidePlacePhoto(
    token: string,
    photoId: string,
    decision: "approve" | "reject",
    rejectInput?: ModerationRejectInput,
  ) {
    return request<ModerationDecision>(
      `/api/v1/moderation/place-photos/${photoId}/${decision}`,
      rejectInput
        ? { method: "POST", body: JSON.stringify(rejectInput) }
        : { method: "POST" },
      token,
    );
  },

  decideCommunityPost(
    token: string,
    postId: string,
    decision: "approve" | "reject",
    rejectInput?: ModerationRejectInput,
  ) {
    return request<ModerationDecision>(
      `/api/v1/moderation/community-posts/${postId}/${decision}`,
      rejectInput
        ? { method: "POST", body: JSON.stringify(rejectInput) }
        : { method: "POST" },
      token,
    );
  },

  decideCommunityComment(
    token: string,
    commentId: string,
    decision: "approve" | "reject",
    rejectInput?: ModerationRejectInput,
  ) {
    return request<ModerationDecision>(
      `/api/v1/moderation/community-comments/${commentId}/${decision}`,
      rejectInput
        ? { method: "POST", body: JSON.stringify(rejectInput) }
        : { method: "POST" },
      token,
    );
  },

  getCommunityComments(
    token: string | null | undefined,
    postId: string,
    params?: { limit?: number; offset?: number },
  ) {
    const query = new URLSearchParams();
    if (params?.limit !== undefined) query.set("limit", String(params.limit));
    if (params?.offset !== undefined) query.set("offset", String(params.offset));
    const suffix = query.toString() ? `?${query.toString()}` : "";
    return request<CommunityCommentPage>(
      `/api/v1/community/posts/${postId}/comments${suffix}`,
      { method: "GET" },
      token,
    );
  },

  createCommunityComment(token: string, postId: string, body: string) {
    return request<CommunityComment>(
      `/api/v1/community/posts/${postId}/comments`,
      {
        method: "POST",
        body: JSON.stringify({ body }),
      },
      token,
    );
  },

  getMyCommunityComments(token: string) {
    return request<CommunityComment[]>("/api/v1/community/comments/mine", { method: "GET" }, token);
  },

  deleteCommunityComment(token: string, commentId: string) {
    return request<void>(`/api/v1/community/comments/${commentId}`, { method: "DELETE" }, token);
  },

  uploadCommunityCommentPhoto(token: string, commentId: string, file: File) {
    return request<Attachment>(
      `/api/v1/community/comments/${commentId}/photos`,
      {
        method: "POST",
        body: uploadForm(file),
      },
      token,
    );
  },

  deleteCommunityCommentPhoto(token: string, commentId: string, photoId: string) {
    return request<void>(
      `/api/v1/community/comments/${commentId}/photos/${photoId}`,
      { method: "DELETE" },
      token,
    );
  },

  setPostReaction(token: string, postId: string, reaction: ReactionType) {
    return request<ReactionSummary>(
      `/api/v1/community/posts/${postId}/reaction`,
      {
        method: "PUT",
        body: JSON.stringify({ reaction }),
      },
      token,
    );
  },

  removePostReaction(token: string, postId: string) {
    return request<ReactionSummary>(
      `/api/v1/community/posts/${postId}/reaction`,
      { method: "DELETE" },
      token,
    );
  },

  setCommentReaction(token: string, commentId: string, reaction: ReactionType) {
    return request<ReactionSummary>(
      `/api/v1/community/comments/${commentId}/reaction`,
      {
        method: "PUT",
        body: JSON.stringify({ reaction }),
      },
      token,
    );
  },

  removeCommentReaction(token: string, commentId: string) {
    return request<ReactionSummary>(
      `/api/v1/community/comments/${commentId}/reaction`,
      { method: "DELETE" },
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

  getCommunityPosts(
    token?: string | null,
    params?: { cityId?: string; limit?: number; offset?: number },
  ) {
    const query = new URLSearchParams();
    if (params?.cityId) query.set("cityId", params.cityId);
    if (params?.limit !== undefined) query.set("limit", String(params.limit));
    if (params?.offset !== undefined) query.set("offset", String(params.offset));
    const suffix = query.toString() ? `?${query.toString()}` : "";
    return request<CommunityPostPage>(
      `/api/v1/community/posts${suffix}`,
      { method: "GET" },
      token,
    );
  },

  getCommunityFeed(
    token: string,
    params?: { limit?: number; offset?: number },
  ) {
    const query = new URLSearchParams();
    query.set("feed", "for-you");
    if (params?.limit !== undefined) query.set("limit", String(params.limit));
    if (params?.offset !== undefined) query.set("offset", String(params.offset));
    return request<CommunityPostPage>(
      `/api/v1/community/posts?${query.toString()}`,
      { method: "GET" },
      token,
    );
  },

  getMyCommunityPosts(token: string) {
    return request<CommunityPost[]>("/api/v1/community/posts/mine", { method: "GET" }, token);
  },

  updateAuthorProfile(token: string, input: AuthorProfileUpdateInput) {
    return request<OwnerProfile>(
      "/api/v1/me/profile",
      {
        method: "PATCH",
        body: JSON.stringify(input),
      },
      token,
    );
  },

  uploadProfileAvatar(token: string, file: File) {
    return request<OwnerProfile>(
      "/api/v1/me/profile/avatar",
      {
        method: "PUT",
        body: uploadForm(file),
      },
      token,
    );
  },

  deleteProfileAvatar(token: string) {
    return request<OwnerProfile>(
      "/api/v1/me/profile/avatar",
      { method: "DELETE" },
      token,
    );
  },

  getPublicProfile(token: string | null | undefined, username: string) {
    return request<PublicAuthorProfile>(
      `/api/v1/profiles/${encodeURIComponent(username)}`,
      { method: "GET" },
      token,
    );
  },

  getProfilePosts(
    token: string | null | undefined,
    username: string,
    params?: { limit?: number; offset?: number },
  ) {
    const query = new URLSearchParams();
    if (params?.limit !== undefined) query.set("limit", String(params.limit));
    if (params?.offset !== undefined) query.set("offset", String(params.offset));
    const suffix = query.toString() ? `?${query.toString()}` : "";
    return request<CommunityPostPage>(
      `/api/v1/profiles/${encodeURIComponent(username)}/posts${suffix}`,
      { method: "GET" },
      token,
    );
  },

  getProfileFollowers(
    token: string | null | undefined,
    username: string,
    params?: { limit?: number; offset?: number },
  ) {
    const query = new URLSearchParams();
    if (params?.limit !== undefined) query.set("limit", String(params.limit));
    if (params?.offset !== undefined) query.set("offset", String(params.offset));
    const suffix = query.toString() ? `?${query.toString()}` : "";
    return request<AuthorListPage>(
      `/api/v1/profiles/${encodeURIComponent(username)}/followers${suffix}`,
      { method: "GET" },
      token,
    );
  },

  getProfileFollowing(
    token: string | null | undefined,
    username: string,
    params?: { limit?: number; offset?: number },
  ) {
    const query = new URLSearchParams();
    if (params?.limit !== undefined) query.set("limit", String(params.limit));
    if (params?.offset !== undefined) query.set("offset", String(params.offset));
    const suffix = query.toString() ? `?${query.toString()}` : "";
    return request<AuthorListPage>(
      `/api/v1/profiles/${encodeURIComponent(username)}/following${suffix}`,
      { method: "GET" },
      token,
    );
  },

  followProfile(token: string, username: string) {
    return request<AuthorFollowState>(
      `/api/v1/profiles/${encodeURIComponent(username)}/follow`,
      { method: "POST" },
      token,
    );
  },

  unfollowProfile(token: string, username: string) {
    return request<AuthorFollowState>(
      `/api/v1/profiles/${encodeURIComponent(username)}/follow`,
      { method: "DELETE" },
      token,
    );
  },

  deleteCommunityPost(token: string, postId: string) {
    return request<void>(`/api/v1/community/posts/${postId}`, { method: "DELETE" }, token);
  },

  uploadCommunityPostPhoto(token: string, postId: string, file: File) {
    return request<Attachment>(
      `/api/v1/community/posts/${postId}/photos`,
      {
        method: "POST",
        body: uploadForm(file),
      },
      token,
    );
  },

  deleteCommunityPostPhoto(token: string, postId: string, photoId: string) {
    return request<void>(
      `/api/v1/community/posts/${postId}/photos/${photoId}`,
      { method: "DELETE" },
      token,
    );
  },

  createBlock(token: string, input: BlockInput) {
    return request<BlockedAuthor>(
      "/api/v1/blocks",
      {
        method: "POST",
        body: JSON.stringify(input),
      },
      token,
    );
  },

  getBlocks(token: string) {
    return request<BlockedAuthor[]>("/api/v1/blocks", { method: "GET" }, token);
  },

  deleteBlock(token: string, blockId: string) {
    return request<void>(`/api/v1/blocks/${blockId}`, { method: "DELETE" }, token);
  },

  createReport(token: string, input: ReportInput) {
    return request<ReportResponse>(
      "/api/v1/reports",
      {
        method: "POST",
        body: JSON.stringify(input),
      },
      token,
    );
  },

  createAppeal(token: string, input: AppealInput) {
    return request<Appeal>(
      "/api/v1/appeals",
      {
        method: "POST",
        body: JSON.stringify(input),
      },
      token,
    );
  },

  getMyAppeals(token: string) {
    return request<Appeal[]>("/api/v1/appeals/mine", { method: "GET" }, token);
  },

  importPlaces(token: string, input: PlaceImportInput) {
    return request<PlaceImportResult>(
      "/api/v1/admin/places/import",
      { method: "POST", body: JSON.stringify(input) },
      token,
    );
  },

  getAdminOverview(token: string) {
    return request<AdminOverview>("/api/v1/admin/overview", { method: "GET" }, token);
  },

  getLaunchReadiness(token: string) {
    return request<LaunchReadiness>(
      "/api/v1/admin/launch-readiness",
      { method: "GET" },
      token,
    );
  },

  getAdminPublications(
    token: string,
    params?: {
      type?: ModerationItemType;
      state?: AdminPublicationState;
      limit?: number;
      offset?: number;
    },
  ) {
    return request<AdminPage<AdminPublicationItem>>(
      `/api/v1/admin/publications${adminQuery(params)}`,
      { method: "GET" },
      token,
    );
  },

  getAdminReports(
    token: string,
    params?: { status?: "ALL" | ReportStatus; limit?: number; offset?: number },
  ) {
    return request<AdminPage<AdminReportItem>>(
      `/api/v1/admin/reports${adminQuery(params)}`,
      { method: "GET" },
      token,
    );
  },

  resolveReport(token: string, reportId: string, note?: string) {
    return request<{ id: string; status: ReportStatus; resolvedAt: string }>(
      `/api/v1/admin/reports/${reportId}/resolve`,
      { method: "POST", body: JSON.stringify({ note: note ?? "" }) },
      token,
    );
  },

  dismissReport(token: string, reportId: string, note?: string) {
    return request<{ id: string; status: ReportStatus; resolvedAt: string }>(
      `/api/v1/admin/reports/${reportId}/dismiss`,
      { method: "POST", body: JSON.stringify({ note: note ?? "" }) },
      token,
    );
  },

  getAdminAppeals(
    token: string,
    params?: { status?: "ALL" | AppealStatus; limit?: number; offset?: number },
  ) {
    return request<AdminPage<AdminAppealItem>>(
      `/api/v1/admin/appeals${adminQuery(params)}`,
      { method: "GET" },
      token,
    );
  },

  upholdAppeal(token: string, appealId: string, note?: string) {
    return request<Appeal>(
      `/api/v1/admin/appeals/${appealId}/uphold`,
      { method: "POST", body: JSON.stringify({ note: note ?? "" }) },
      token,
    );
  },

  overturnAppeal(token: string, appealId: string, note?: string) {
    return request<Appeal>(
      `/api/v1/admin/appeals/${appealId}/overturn`,
      { method: "POST", body: JSON.stringify({ note: note ?? "" }) },
      token,
    );
  },

  getAdminUsers(
    token: string,
    params?: {
      q?: string;
      status?: "ALL" | "ACTIVE" | "BLOCKED";
      role?: "ALL" | UserRole;
      limit?: number;
      offset?: number;
    },
  ) {
    return request<AdminPage<AdminUserItem>>(
      `/api/v1/admin/users${adminQuery(params)}`,
      { method: "GET" },
      token,
    );
  },

  changeUserRole(token: string, userId: string, role: "USER" | "MODERATOR") {
    return request<AdminUserItem>(
      `/api/v1/admin/users/${userId}/role`,
      { method: "PATCH", body: JSON.stringify({ role }) },
      token,
    );
  },

  changeUserTrust(token: string, userId: string, trusted: boolean) {
    return request<AdminUserItem>(
      `/api/v1/admin/users/${userId}/trust`,
      { method: "PATCH", body: JSON.stringify({ trusted }) },
      token,
    );
  },

  startTelegramPhone(token: string) {
    return request<TelegramPhoneStartResponse>(
      "/api/v1/me/phone/telegram/start",
      { method: "POST" },
      token,
    );
  },

  getTelegramPhoneStatus(token: string) {
    return request<TelegramPhoneStatusResponse>(
      "/api/v1/me/phone/telegram/status",
      { method: "GET" },
      token,
    );
  },

  blockUser(token: string, userId: string, reason: string) {
    return request<AdminUserItem>(
      `/api/v1/admin/users/${userId}/block`,
      { method: "POST", body: JSON.stringify({ reason }) },
      token,
    );
  },

  unblockUser(token: string, userId: string) {
    return request<AdminUserItem>(
      `/api/v1/admin/users/${userId}/unblock`,
      { method: "POST" },
      token,
    );
  },

  getAdminQuarantine(
    token: string,
    params?: { status?: "ALL" | QuarantineStatus; limit?: number; offset?: number },
  ) {
    return request<AdminPage<AdminQuarantineItem>>(
      `/api/v1/admin/quarantine${adminQuery(params)}`,
      { method: "GET" },
      token,
    );
  },

  purgeQuarantineFile(token: string, quarantineId: string) {
    return request<QuarantinePurgeResponse>(
      `/api/v1/admin/quarantine/${quarantineId}/purge`,
      { method: "POST" },
      token,
    );
  },

  getAdminAudit(token: string, params?: { limit?: number; offset?: number }) {
    return request<AdminPage<AdminAuditItem>>(
      `/api/v1/admin/audit${adminQuery(params)}`,
      { method: "GET" },
      token,
    );
  },
};

function adminQuery(params?: Record<string, string | number | undefined>): string {
  if (!params) return "";
  const query = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== "") query.set(key, String(value));
  }
  const suffix = query.toString();
  return suffix ? `?${suffix}` : "";
}
