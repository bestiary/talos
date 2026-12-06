package ua.talos.symbology.api;

public record SidcTranslationDto(
        long id,
        String scope,
        String symbolSet,
        String code,
        String nameUk,
        String nameEn,
        String keywordsUk
) {
}
