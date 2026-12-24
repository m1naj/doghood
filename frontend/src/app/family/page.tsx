"use client";

import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Suspense, useCallback, useEffect, useState, type FormEvent } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import {
  api,
  errorMessage,
  type HouseholdAssignableRole,
  type HouseholdInvitation,
  type HouseholdInvitationPreview,
  type HouseholdMember,
  type HouseholdOverview,
  type HouseholdRole,
} from "@/lib/api";
import { formatPlaceDate } from "@/lib/place-format";
import { useAuth } from "@/lib/auth-store";

type LoadStatus = "idle" | "loading" | "ready" | "error";

const ROLE_LABELS: Record<HouseholdAssignableRole, string> = {
  FAMILY_ADMIN: "Семейный администратор",
  MEMBER: "Участник",
};

const STATUS_LABELS: Record<HouseholdInvitation["status"], string> = {
  PENDING: "Ожидает ответа",
  ACCEPTED: "Принято",
  DECLINED: "Отклонено",
  REVOKED: "Отозвано",
  EXPIRED: "Истекло",
};

function roleLabel(role: HouseholdRole): string {
  if (role === "OWNER") return "Владелец";
  return ROLE_LABELS[role];
}

function statusBadgeClass(status: HouseholdInvitation["status"]): string {
  if (status === "PENDING") return "badge badge--warn";
  if (status === "ACCEPTED") return "badge";
  return "badge badge--muted";
}

function roleBadgeClass(role: HouseholdAssignableRole): string {
  return role === "FAMILY_ADMIN" ? "badge" : "badge badge--muted";
}

function formatFamilyDate(raw: string | null): string {
  if (!raw) return "—";
  const date = new Date(raw);
  if (Number.isNaN(date.getTime())) return "—";
  return new Intl.DateTimeFormat("ru-RU", {
    day: "numeric",
    month: "long",
    year: "numeric",
  }).format(date);
}

function FamilyContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { token } = useAuth();
  const inviteToken = searchParams.get("invite")?.trim() || null;

  const [overview, setOverview] = useState<HouseholdOverview | null>(null);
  const [overviewStatus, setOverviewStatus] = useState<LoadStatus>(token ? "loading" : "idle");
  const [overviewError, setOverviewError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [notice, setNotice] = useState<string | null>(null);

  const [inviteEmail, setInviteEmail] = useState("");
  const [inviteRole, setInviteRole] = useState<HouseholdAssignableRole>("MEMBER");
  const [invitePending, setInvitePending] = useState(false);
  const [inviteError, setInviteError] = useState<string | null>(null);

  const [busyMemberId, setBusyMemberId] = useState<string | null>(null);
  const [confirmRemoveId, setConfirmRemoveId] = useState<string | null>(null);
  const [memberErrors, setMemberErrors] = useState<Record<string, string>>({});
  const [busyInvitationId, setBusyInvitationId] = useState<string | null>(null);
  const [invitationErrors, setInvitationErrors] = useState<Record<string, string>>({});

  const [invitePreview, setInvitePreview] = useState<HouseholdInvitationPreview | null>(null);
  const [invitePreviewStatus, setInvitePreviewStatus] = useState<LoadStatus>("idle");
  const [invitePreviewError, setInvitePreviewError] = useState<string | null>(null);
  const [inviteActionPending, setInviteActionPending] = useState(false);
  const [inviteActionError, setInviteActionError] = useState<string | null>(null);

  const authToken = token;

  const reloadOverview = useCallback(() => {
    setReloadKey((key) => key + 1);
  }, []);

  useEffect(() => {
    if (!authToken) {
      setOverview(null);
      setOverviewStatus("idle");
      return;
    }
    let cancelled = false;
    setOverviewStatus("loading");
    setOverviewError(null);
    api.getHousehold(authToken)
      .then((data) => {
        if (cancelled) return;
        setOverview(data);
        setOverviewStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setOverviewError(errorMessage(cause));
        setOverviewStatus("error");
      });
    return () => {
      cancelled = true;
    };
  }, [authToken, reloadKey]);

  useEffect(() => {
    if (!authToken || !inviteToken) {
      setInvitePreview(null);
      setInvitePreviewStatus("idle");
      setInvitePreviewError(null);
      setInviteActionError(null);
      return;
    }
    let cancelled = false;
    setInvitePreviewStatus("loading");
    setInvitePreviewError(null);
    setInviteActionError(null);
    api.getHouseholdInvitationPreview(authToken, inviteToken)
      .then((preview) => {
        if (cancelled) return;
        setInvitePreview(preview);
        setInvitePreviewStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setInvitePreviewError(errorMessage(cause));
        setInvitePreviewStatus("error");
      });
    return () => {
      cancelled = true;
    };
  }, [authToken, inviteToken]);

  if (!authToken) {
    return (
      <Screen title="Семья и доступ" subtitle="Общий доступ к собакам для близких">
        <div className="family-stack">
          {inviteToken ? (
            <section className="card family-invite" aria-labelledby="family-guest-invite-title">
              <h2 className="section-title" id="family-guest-invite-title">
                Приглашение в семью
              </h2>
              <p className="form-hint">
                Чтобы принять приглашение, войдите или зарегистрируйтесь с email, на который
                пришло письмо, а затем снова откройте ссылку из письма.
              </p>
              <div className="form-actions">
                <Link
                  className="button button--primary"
                  href={`/login?next=${encodeURIComponent(`/family?invite=${inviteToken}`)}`}
                >
                  Войти
                </Link>
                <Link className="button button--secondary" href="/register">
                  Зарегистрироваться
                </Link>
              </div>
            </section>
          ) : null}
          <StatePanel
            kind="empty"
            title="Войдите в аккаунт"
            description="После входа здесь можно пригласить членов семьи и управлять их доступом к собакам."
            action={{ href: "/login", label: "Войти" }}
          />
        </div>
      </Screen>
    );
  }

  async function onInvite(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!authToken) return;
    const email = inviteEmail.trim();
    if (!email) {
      setInviteError("Введите email приглашённого.");
      return;
    }
    setInvitePending(true);
    setInviteError(null);
    setNotice(null);
    try {
      const created = await api.inviteHouseholdMember(authToken, email, inviteRole);
      setInviteEmail("");
      setInviteRole("MEMBER");
      setNotice(
        `Приглашение отправлено на ${created.email} с ролью «${ROLE_LABELS[created.role]}». Ссылка действует до ${formatPlaceDate(created.expiresAt)}.`,
      );
      reloadOverview();
    } catch (cause) {
      setInviteError(errorMessage(cause));
    } finally {
      setInvitePending(false);
    }
  }

  async function onRevoke(invitation: HouseholdInvitation) {
    if (!authToken) return;
    setBusyInvitationId(invitation.id);
    setInvitationErrors((previous) => {
      const next = { ...previous };
      delete next[invitation.id];
      return next;
    });
    setNotice(null);
    try {
      await api.revokeHouseholdInvitation(authToken, invitation.id);
      setNotice(`Приглашение для ${invitation.email} отозвано.`);
      reloadOverview();
    } catch (cause) {
      setInvitationErrors((previous) => ({
        ...previous,
        [invitation.id]: errorMessage(cause),
      }));
    } finally {
      setBusyInvitationId(null);
    }
  }

  async function onChangeRole(member: HouseholdMember, nextRole: HouseholdAssignableRole) {
    if (!authToken || member.role === nextRole) return;
    setBusyMemberId(member.userId);
    setMemberErrors((previous) => {
      const next = { ...previous };
      delete next[member.userId];
      return next;
    });
    setNotice(null);
    try {
      await api.changeHouseholdMemberRole(authToken, member.userId, nextRole);
      setNotice(`Роль ${member.email} изменена: ${ROLE_LABELS[nextRole]}.`);
      reloadOverview();
    } catch (cause) {
      setMemberErrors((previous) => ({
        ...previous,
        [member.userId]: errorMessage(cause),
      }));
    } finally {
      setBusyMemberId(null);
    }
  }

  async function onRemoveMember(member: HouseholdMember) {
    if (!authToken) return;
    setBusyMemberId(member.userId);
    setMemberErrors((previous) => {
      const next = { ...previous };
      delete next[member.userId];
      return next;
    });
    setNotice(null);
    try {
      await api.removeHouseholdMember(authToken, member.userId);
      setConfirmRemoveId(null);
      setNotice(`${member.email} больше не имеет доступа к вашим собакам.`);
      reloadOverview();
    } catch (cause) {
      setMemberErrors((previous) => ({
        ...previous,
        [member.userId]: errorMessage(cause),
      }));
    } finally {
      setBusyMemberId(null);
    }
  }

  async function onAcceptInvitation() {
    if (!authToken || !inviteToken || !invitePreview) return;
    setInviteActionPending(true);
    setInviteActionError(null);
    try {
      await api.acceptHouseholdInvitation(authToken, inviteToken);
      setNotice(`Приглашение принято: вам открыт доступ к собакам ${invitePreview.ownerEmail}.`);
      router.replace("/family");
      reloadOverview();
    } catch (cause) {
      setInviteActionError(errorMessage(cause));
    } finally {
      setInviteActionPending(false);
    }
  }

  async function onDeclineInvitation() {
    if (!authToken || !inviteToken) return;
    setInviteActionPending(true);
    setInviteActionError(null);
    try {
      await api.declineHouseholdInvitation(authToken, inviteToken);
      setNotice("Приглашение отклонено.");
      router.replace("/family");
      reloadOverview();
    } catch (cause) {
      setInviteActionError(errorMessage(cause));
    } finally {
      setInviteActionPending(false);
    }
  }

  return (
    <Screen title="Семья и доступ" subtitle="Общий доступ к собакам для близких">
      <div className="family-stack">
        {notice ? (
          <p className="success-banner" role="status">
            {notice}
          </p>
        ) : null}

        {inviteToken ? (
          <section className="card family-invite" aria-labelledby="family-invite-accept-title">
            <h2 className="section-title" id="family-invite-accept-title">
              Приглашение в семью
            </h2>
            {invitePreviewStatus === "loading" ? (
              <StatePanel kind="loading" title="Проверяем приглашение" description="Подождите немного." />
            ) : null}
            {invitePreviewStatus === "error" ? (
              <StatePanel
                kind="error"
                title="Приглашение недоступно"
                description={invitePreviewError ?? "Проверьте ссылку или попросите новое приглашение."}
                action={{ href: "/family", label: "К семье и доступу" }}
              />
            ) : null}
            {invitePreviewStatus === "ready" && invitePreview ? (
              <>
                <p className="family-invite__text">
                  <strong>{invitePreview.ownerEmail}</strong> приглашает вас в семейный доступ
                  с ролью «{roleLabel(invitePreview.role)}».
                </p>
                <p className="form-hint">
                  Доступ действует до {formatFamilyDate(invitePreview.expiresAt)}. После принятия
                  общие собаки появятся в вашем списке; управлять составом семьи останется
                  владелец.
                </p>
                {inviteActionError ? (
                  <p className="form-error" role="alert">
                    {inviteActionError}
                  </p>
                ) : null}
                <div className="form-actions">
                  <button
                    className="button button--primary"
                    type="button"
                    onClick={onAcceptInvitation}
                    disabled={inviteActionPending}
                  >
                    {inviteActionPending ? "Обрабатываем…" : "Принять приглашение"}
                  </button>
                  <button
                    className="button button--secondary"
                    type="button"
                    onClick={onDeclineInvitation}
                    disabled={inviteActionPending}
                  >
                    Отклонить
                  </button>
                </div>
              </>
            ) : null}
          </section>
        ) : null}

        {overviewStatus === "loading" && !overview ? (
          <StatePanel kind="loading" title="Загружаем семью" description="Подождите немного." />
        ) : null}

        {overviewStatus === "error" && !overview ? (
          <>
            <StatePanel
              kind="error"
              title="Не удалось загрузить семейный доступ"
              description={overviewError ?? "Попробуйте ещё раз."}
            />
            <div className="section-actions">
              <button className="button button--secondary" type="button" onClick={reloadOverview}>
                Повторить
              </button>
            </div>
          </>
        ) : null}

        {overview ? (
          <>
            {overviewError ? (
              <p className="form-error" role="alert">
                {overviewError}
              </p>
            ) : null}
            <section className="card family-section" aria-labelledby="family-members-title">
              <div>
                <h2 className="section-title" id="family-members-title">
                  Участники семьи
                </h2>
                <p className="form-hint">
                  Вы — владелец своих собак. Приглашённые видят общих собак в своём списке:
                  семейный администратор помогает вести профиль, медкарту и напоминания,
                  участник может читать данные и отмечать напоминания выполненными.
                </p>
              </div>

              {overview.members.length === 0 ? (
                <StatePanel
                  kind="empty"
                  title="В семье пока никого нет"
                  description="Пригласите близких по email — они получат письмо со ссылкой для принятия приглашения."
                />
              ) : (
                <div className="family-list">
                  {overview.members.map((member) => {
                    const busy = busyMemberId === member.userId;
                    const error = memberErrors[member.userId];
                    const nextRole: HouseholdAssignableRole =
                      member.role === "MEMBER" ? "FAMILY_ADMIN" : "MEMBER";
                    const confirming = confirmRemoveId === member.userId;
                    return (
                      <article
                        key={member.userId}
                        className="family-card card"
                        aria-label={`Участник семьи ${member.email}`}
                      >
                        <div className="family-card__header">
                          <div>
                            <p className="family-card__email">{member.email}</p>
                            <p className="form-hint">
                              В семье с {formatFamilyDate(member.joinedAt)}
                            </p>
                          </div>
                          <span className={roleBadgeClass(member.role)}>
                            {roleLabel(member.role)}
                          </span>
                        </div>
                        {error ? (
                          <p className="form-error" role="alert">
                            {error}
                          </p>
                        ) : null}
                        {confirming ? (
                          <div className="danger-zone__confirm">
                            <button
                              className="button button--danger"
                              type="button"
                              onClick={() => onRemoveMember(member)}
                              disabled={busy}
                            >
                              {busy ? "Удаляем…" : "Да, удалить из семьи"}
                            </button>
                            <button
                              className="button button--secondary"
                              type="button"
                              onClick={() => setConfirmRemoveId(null)}
                              disabled={busy}
                            >
                              Отмена
                            </button>
                          </div>
                        ) : (
                          <div className="family-card__actions">
                            <button
                              className="button button--secondary"
                              type="button"
                              onClick={() => onChangeRole(member, nextRole)}
                              disabled={busy}
                            >
                              {busy
                                ? "Сохраняем…"
                                : member.role === "MEMBER"
                                  ? "Сделать семейным администратором"
                                  : "Сделать участником"}
                            </button>
                            <button
                              className="button button--secondary"
                              type="button"
                              onClick={() => setConfirmRemoveId(member.userId)}
                              disabled={busy}
                            >
                              Удалить из семьи
                            </button>
                          </div>
                        )}
                      </article>
                    );
                  })}
                </div>
              )}

              <form className="family-invite-form" onSubmit={onInvite} noValidate>
                <h3 className="family-subtitle">Пригласить в семью</h3>
                <div className="family-invite-form__grid">
                  <div className="form-field">
                    <label htmlFor="family-invite-email">Email приглашённого</label>
                    <input
                      id="family-invite-email"
                      type="email"
                      inputMode="email"
                      autoComplete="off"
                      maxLength={320}
                      value={inviteEmail}
                      onChange={(event) => {
                        setInviteEmail(event.target.value);
                        setInviteError(null);
                      }}
                      disabled={invitePending}
                      required
                    />
                  </div>
                  <div className="form-field">
                    <label htmlFor="family-invite-role">Роль</label>
                    <select
                      id="family-invite-role"
                      value={inviteRole}
                      onChange={(event) =>
                        setInviteRole(event.target.value as HouseholdAssignableRole)
                      }
                      disabled={invitePending}
                    >
                      <option value="MEMBER">Участник</option>
                      <option value="FAMILY_ADMIN">Семейный администратор</option>
                    </select>
                  </div>
                </div>
                <p className="form-hint">
                  На указанный email придёт письмо со ссылкой. Принять приглашение сможет
                  только пользователь с этим же подтверждённым email. Ссылка действует 7 дней.
                </p>
                {inviteError ? (
                  <p className="form-error" role="alert">
                    {inviteError}
                  </p>
                ) : null}
                <div className="form-actions">
                  <button
                    className="button button--primary"
                    type="submit"
                    disabled={invitePending}
                  >
                    {invitePending ? "Отправляем…" : "Пригласить"}
                  </button>
                </div>
              </form>
            </section>

            <section className="card family-section" aria-labelledby="family-invitations-title">
              <div>
                <h2 className="section-title" id="family-invitations-title">
                  Приглашения
                </h2>
                <p className="form-hint">
                  Отправленные вами приглашения и их статус. Ожидающее приглашение можно
                  отозвать до ответа.
                </p>
              </div>
              {overview.invitations.length === 0 ? (
                <p className="form-hint">Вы ещё не отправляли приглашений.</p>
              ) : (
                <div className="family-list">
                  {overview.invitations.map((invitation) => {
                    const busy = busyInvitationId === invitation.id;
                    const error = invitationErrors[invitation.id];
                    return (
                      <article
                        key={invitation.id}
                        className="family-card card"
                        aria-label={`Приглашение для ${invitation.email}`}
                      >
                        <div className="family-card__header">
                          <div>
                            <p className="family-card__email">{invitation.email}</p>
                            <p className="form-hint">
                              {roleLabel(invitation.role)} · отправлено{" "}
                              {formatFamilyDate(invitation.createdAt)} · действует до{" "}
                              {formatFamilyDate(invitation.expiresAt)}
                            </p>
                          </div>
                          <span className={statusBadgeClass(invitation.status)}>
                            {STATUS_LABELS[invitation.status]}
                          </span>
                        </div>
                        {error ? (
                          <p className="form-error" role="alert">
                            {error}
                          </p>
                        ) : null}
                        {invitation.status === "PENDING" ? (
                          <div className="family-card__actions">
                            <button
                              className="button button--secondary"
                              type="button"
                              onClick={() => onRevoke(invitation)}
                              disabled={busy}
                            >
                              {busy ? "Отзываем…" : "Отозвать приглашение"}
                            </button>
                          </div>
                        ) : null}
                      </article>
                    );
                  })}
                </div>
              )}
            </section>

            <section className="card family-section" aria-labelledby="family-shared-title">
              <div>
                <h2 className="section-title" id="family-shared-title">
                  Доступ, открытый мне
                </h2>
                <p className="form-hint">
                  Семьи, которые поделились с вами своими собаками. Управлять составом и
                  ролями может только владелец семьи.
                </p>
              </div>
              {overview.sharedWithMe.length === 0 ? (
                <p className="form-hint">Вас пока не приглашали в другие семьи.</p>
              ) : (
                <div className="family-list">
                  {overview.sharedWithMe.map((shared) => (
                    <article
                      key={shared.ownerId}
                      className="family-card card"
                      aria-label={`Семья ${shared.ownerEmail}`}
                    >
                      <div className="family-card__header">
                        <div>
                          <p className="family-card__email">{shared.ownerEmail}</p>
                          <p className="form-hint">
                            Доступ с {formatFamilyDate(shared.joinedAt)}
                          </p>
                        </div>
                        <span className={roleBadgeClass(shared.role)}>
                          {roleLabel(shared.role)}
                        </span>
                      </div>
                    </article>
                  ))}
                </div>
              )}
            </section>
          </>
        ) : null}
      </div>
    </Screen>
  );
}

export default function FamilyPage() {
  return (
    <Suspense
      fallback={
        <Screen title="Семья и доступ" subtitle="Общий доступ к собакам для близких">
          <StatePanel kind="loading" title="Загружаем семейный доступ" description="Подождите немного." />
        </Screen>
      }
    >
      <FamilyContent />
    </Suspense>
  );
}
