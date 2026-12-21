import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";

export default function DogPage() {
  return (
    <Screen title="Моя собака" subtitle="Профиль, здоровье и документы">
      <StatePanel
        kind="empty"
        title="Профилей собаки пока нет"
        description="Добавление питомца, журнал здоровья и напоминания появятся в следующих срезах. Документы останутся приватными."
      />
    </Screen>
  );
}
