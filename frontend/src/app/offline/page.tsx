"use client";

import Link from "next/link";
import { Screen } from "@/components/Screen";

export default function OfflinePage() {
  return (
    <Screen title="Нет соединения" subtitle="Doghood offline">
      <section className="card" aria-labelledby="offline-title">
        <h2 className="section-title" id="offline-title">
          Интернет сейчас недоступен
        </h2>
        <p className="form-hint">
          Мы не показываем устаревшие данные и не сохраняем изменения, пока нет связи.
          Проверьте подключение и попробуйте открыть страницу снова.
        </p>
        <div className="section-actions">
          <button
            type="button"
            className="button button--primary"
            onClick={() => window.location.reload()}
          >
            Повторить
          </button>
          <Link className="button button--secondary" href="/">
            На главную
          </Link>
        </div>
      </section>
    </Screen>
  );
}
