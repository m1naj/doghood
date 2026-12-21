import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";

export default function MapPage() {
  return (
    <Screen title="Карта" subtitle="Проверенные места рядом">
      <StatePanel
        kind="empty"
        title="Места пока не загружены"
        description="Мы добавим места после выбора пилотного города и проверки источника данных. Выдуманных карточек здесь не будет."
      />
    </Screen>
  );
}
