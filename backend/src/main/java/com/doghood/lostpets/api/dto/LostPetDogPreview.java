package com.doghood.lostpets.api.dto;

import com.doghood.pets.api.dto.DogPhotoResponse;

/**
 * Minimal dog details shown in a public report when the owner explicitly linked
 * their own dog. Never includes notes, birth date, owner identity or health data.
 */
public record LostPetDogPreview(
        String name,
        String breed,
        String sex,
        DogPhotoResponse photo
) {
}
