import Link from "next/link";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";

export default function CommunityPage() {
  return (
    <Screen title="Сообщество" subtitle="Локальные объявления и будущие события">
      <div className="community-hub">
        <section className="card community-entry" aria-labelledby="community-lost-pets-title">
          <div>
            <h2 className="section-title" id="community-lost-pets-title">
              Потеряшки
            </h2>
            <p className="form-hint">
              Пропала или нашлась собака? Подайте объявление с приблизительной зоной — после
              проверки модератором его увидят пользователи вашего города. Точное
              местоположение не публикуется.
            </p>
          </div>
          <Link className="button button--primary" href="/lost-pets">
            Открыть доску объявлений
          </Link>
        </section>

        <StatePanel
          kind="empty"
          title="Пока ничего нет"
          description="Локальные прогулки, встречи или группы появятся здесь после выбора одного сценария сообщества. Выдуманных публикаций и активности нет."
        />
      </div>
    </Screen>
  );
}
