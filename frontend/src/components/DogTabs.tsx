import Link from "next/link";

type DogTabsProps = {
  dogId: string;
  active: "profile" | "health" | "reminders" | "gallery";
};

const tabs = [
  { key: "profile", label: "Профиль", suffix: "" },
  { key: "health", label: "Здоровье", suffix: "/health" },
  { key: "reminders", label: "Напоминания", suffix: "/reminders" },
  { key: "gallery", label: "Галерея", suffix: "/gallery" },
] as const;

export function DogTabs({ dogId, active }: DogTabsProps) {
  return (
    <nav className="dog-tabs" aria-label="Разделы питомца">
      {tabs.map((tab) => (
        <Link
          key={tab.key}
          href={`/dog/${dogId}${tab.suffix}`}
          className="dog-tabs__link"
          aria-current={tab.key === active ? "page" : undefined}
        >
          {tab.label}
        </Link>
      ))}
    </nav>
  );
}
