"use client";

import { CityPicker } from "@/components/CityPicker";
import type { City } from "@/lib/api";

type PublicCityChooserProps = {
  titleId: string;
  title: string;
  description: string;
  selectedCity: City | null;
  onSelect: (city: City) => void;
};

export function PublicCityChooser({
  titleId,
  title,
  description,
  selectedCity,
  onSelect,
}: PublicCityChooserProps) {
  return (
    <section className="card city-form" aria-labelledby={titleId}>
      <div>
        <h2 className="section-title" id={titleId}>
          {title}
        </h2>
        <p className="form-hint">{description}</p>
      </div>
      <CityPicker
        token={null}
        selectedCityId={selectedCity?.id ?? null}
        onSelect={onSelect}
      />
      <p className="city-selection" role="status">
        {selectedCity
          ? `Выбран город: ${selectedCity.name}${selectedCity.region && selectedCity.region !== selectedCity.name ? ` (${selectedCity.region})` : ""}.`
          : "Город пока не выбран."}
      </p>
    </section>
  );
}
