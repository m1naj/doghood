import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";

export default function CommunityPage() {
  return (
    <Screen title="Сообщество" subtitle="Локальные события и объявления">
      <StatePanel
        kind="empty"
        title="Пока ничего нет"
        description="Мы выберем один сценарий — прогулки/встречи или локальные группы — после интервью. Публикаций и выдуманной активности здесь нет."
      />
    </Screen>
  );
}
