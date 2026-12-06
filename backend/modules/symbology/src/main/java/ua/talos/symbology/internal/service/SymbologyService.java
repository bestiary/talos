package ua.talos.symbology.internal.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.talos.shared.api.AuditLogRequestedEvent;
import ua.talos.shared.api.AuthenticatedUser;
import ua.talos.shared.api.CurrentUserProvider;
import ua.talos.shared.api.ForbiddenException;
import ua.talos.shared.api.ResourceNotFoundException;
import ua.talos.symbology.api.SavedSymbolDto;
import ua.talos.symbology.api.Sidc20;
import ua.talos.symbology.api.SidcTranslationDto;
import ua.talos.symbology.api.SymbologyQueryService;
import ua.talos.symbology.api.SymbologyStandard;
import ua.talos.symbology.internal.persistence.SavedSymbolEntity;
import ua.talos.symbology.internal.persistence.SavedSymbolRepository;
import ua.talos.symbology.internal.persistence.SidcTranslationEntity;
import ua.talos.symbology.internal.persistence.SidcTranslationRepository;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class SymbologyService implements SymbologyQueryService {

    private final SavedSymbolRepository symbolRepo;
    private final SidcTranslationRepository translationRepo;
    private final CurrentUserProvider currentUserProvider;
    private final ApplicationEventPublisher eventPublisher;

    public SymbologyService(
            SavedSymbolRepository symbolRepo,
            SidcTranslationRepository translationRepo,
            CurrentUserProvider currentUserProvider,
            ApplicationEventPublisher eventPublisher
    ) {
        this.symbolRepo = symbolRepo;
        this.translationRepo = translationRepo;
        this.currentUserProvider = currentUserProvider;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public Sidc20 validateSidc(String sidc20) {
        return Sidc20.parse(sidc20);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SavedSymbolDto> findSavedSymbolById(UUID id) {
        return symbolRepo.findById(id).map(SymbologyService::toDto);
    }

    @Transactional(readOnly = true)
    public List<SavedSymbolDto> listSavedSymbols(String query, String symbolSet, String category, String tag) {
        String q = normalize(query);
        String ss = normalize(symbolSet);
        String cat = normalize(category);
        String tagFilter = normalize(tag);

        return symbolRepo.findAllByOrderBySystemPresetDescUpdatedAtDesc().stream()
                .filter(e -> ss.isEmpty() || e.getSidc20().substring(4, 6).equals(ss))
                .filter(e -> cat.isEmpty() || normalize(e.getCategory()).equals(cat))
                .filter(e -> tagFilter.isEmpty() || e.getTags().stream().anyMatch(t -> normalize(t).equals(tagFilter)))
                .filter(e -> matchesQuery(e, q))
                .map(SymbologyService::toDto)
                .toList();
    }

    @Transactional
    public SavedSymbolDto createSavedSymbol(
            String name,
            SymbologyStandard standard,
            String sidcRaw,
            Map<String, String> amplifiers,
            List<String> tags,
            String category,
            String notes,
            boolean systemPreset,
            String ipAddress
    ) {
        Sidc20 parsed = Sidc20.parse(sidcRaw);
        AuthenticatedUser actor = currentUserProvider.currentUser().orElse(null);
        boolean markSystem = systemPreset && actor != null && actor.isAdmin();

        Instant now = Instant.now();
        SavedSymbolEntity saved = symbolRepo.save(new SavedSymbolEntity(
                UUID.randomUUID(),
                name.trim(),
                standard == null ? SymbologyStandard.APP6 : standard,
                parsed.code(),
                sanitizeAmplifiers(amplifiers),
                sanitizeTags(tags),
                blankToNull(category),
                blankToNull(notes),
                actor != null ? actor.userId() : null,
                actor != null ? actor.username() : "system",
                markSystem,
                now
        ));

        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                "SYMBOL_CREATED", "SAVED_SYMBOL", saved.getId().toString(),
                Map.of("name", saved.getName(), "sidc20", saved.getSidc20()), ipAddress
        ));
        return toDto(saved);
    }

    @Transactional
    public SavedSymbolDto updateSavedSymbol(
            UUID id,
            String name,
            SymbologyStandard standard,
            String sidcRaw,
            Map<String, String> amplifiers,
            List<String> tags,
            String category,
            String notes,
            String ipAddress
    ) {
        SavedSymbolEntity entity = symbolRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("SYMBOL_NOT_FOUND", "Saved symbol not found: " + id));
        ensureCanModify(entity);

        if (name != null && !name.isBlank()) entity.setName(name.trim());
        if (standard != null) entity.setStandard(standard);
        if (sidcRaw != null && !sidcRaw.isBlank()) entity.setSidc20(Sidc20.parse(sidcRaw).code());
        if (amplifiers != null) entity.setAmplifiers(sanitizeAmplifiers(amplifiers));
        if (tags != null) entity.setTags(sanitizeTags(tags));
        if (category != null) entity.setCategory(blankToNull(category));
        if (notes != null) entity.setNotes(blankToNull(notes));
        entity.setUpdatedAt(Instant.now());

        SavedSymbolEntity saved = symbolRepo.save(entity);
        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                "SYMBOL_UPDATED", "SAVED_SYMBOL", saved.getId().toString(),
                Map.of("name", saved.getName(), "sidc20", saved.getSidc20()), ipAddress
        ));
        return toDto(saved);
    }

    @Transactional
    public void deleteSavedSymbol(UUID id, String ipAddress) {
        SavedSymbolEntity entity = symbolRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("SYMBOL_NOT_FOUND", "Saved symbol not found: " + id));
        ensureCanModify(entity);
        symbolRepo.delete(entity);

        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                "SYMBOL_DELETED", "SAVED_SYMBOL", id.toString(),
                Map.of("name", entity.getName(), "sidc20", entity.getSidc20()), ipAddress
        ));
    }

    @Transactional(readOnly = true)
    public List<SidcTranslationDto> listTranslations(String scope, String symbolSet) {
        String scopeFilter = normalize(scope).toUpperCase(Locale.ROOT);
        String ssFilter = normalize(symbolSet);
        return translationRepo.findAllByOrderByScopeAscSymbolSetAscCodeAsc().stream()
                .filter(t -> scopeFilter.isEmpty() || t.getScope().equals(scopeFilter))
                .filter(t -> ssFilter.isEmpty() || t.getSymbolSet().equals(ssFilter))
                .map(t -> new SidcTranslationDto(
                        t.getId(), t.getScope(), t.getSymbolSet(), t.getCode(),
                        t.getNameUk(), t.getNameEn(), t.getKeywordsUk()
                ))
                .toList();
    }

    @Transactional
    public SidcTranslationDto upsertTranslation(
            String scope, String symbolSet, String code,
            String nameUk, String nameEn, String keywordsUk, String ipAddress
    ) {
        String normScope = scope.trim().toUpperCase(Locale.ROOT);
        String normSs = symbolSet == null ? "" : symbolSet.trim();
        String normCode = code.trim();

        SidcTranslationEntity entity = translationRepo
                .findByScopeAndSymbolSetAndCode(normScope, normSs, normCode)
                .orElseGet(() -> new SidcTranslationEntity(normScope, normSs, normCode, nameUk.trim(), nameEn.trim(), keywordsUk));
        entity.setNameUk(nameUk.trim());
        entity.setNameEn(nameEn.trim());
        entity.setKeywordsUk(keywordsUk == null ? "" : keywordsUk.trim());

        SidcTranslationEntity saved = translationRepo.save(entity);
        eventPublisher.publishEvent(AuditLogRequestedEvent.now(
                "SYMBOL_TRANSLATION_SAVED", "SIDC_TRANSLATION", saved.getId().toString(),
                Map.of("scope", saved.getScope(), "code", saved.getCode()), ipAddress
        ));
        return new SidcTranslationDto(
                saved.getId(), saved.getScope(), saved.getSymbolSet(), saved.getCode(),
                saved.getNameUk(), saved.getNameEn(), saved.getKeywordsUk()
        );
    }

    private void ensureCanModify(SavedSymbolEntity entity) {
        AuthenticatedUser actor = currentUserProvider.currentUser().orElse(null);
        if (actor == null) {
            throw new ForbiddenException("FORBIDDEN", "Authentication required");
        }
        if (entity.isSystemPreset()) {
            if (!actor.isAdmin()) {
                throw new ForbiddenException("SYSTEM_PRESET_LOCKED", "Only ADMIN can modify system presets");
            }
            return;
        }
        boolean isOwner = entity.getOwnerId() != null && entity.getOwnerId().equals(actor.userId());
        if (!isOwner && !actor.isAdminOrExcon()) {
            throw new ForbiddenException("SYMBOL_EDIT_FORBIDDEN", "Cannot modify another user's saved symbol");
        }
    }

    private static boolean matchesQuery(SavedSymbolEntity e, String q) {
        if (q.isEmpty()) return true;
        if (normalize(e.getName()).contains(q)) return true;
        if (e.getSidc20().contains(q)) return true;
        if (normalize(e.getNotes()).contains(q)) return true;
        return e.getTags().stream().anyMatch(t -> normalize(t).contains(q));
    }

    private static Map<String, String> sanitizeAmplifiers(Map<String, String> raw) {
        Map<String, String> result = new LinkedHashMap<>();
        if (raw == null) return result;
        raw.forEach((k, v) -> {
            if (k != null && !k.isBlank() && v != null && !v.isBlank()) {
                result.put(k.trim(), v.trim());
            }
        });
        return result;
    }

    private static List<String> sanitizeTags(List<String> raw) {
        if (raw == null) return List.of();
        return raw.stream()
                .filter(t -> t != null && !t.isBlank())
                .map(String::trim)
                .distinct()
                .limit(20)
                .toList();
    }

    private static String normalize(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private static SavedSymbolDto toDto(SavedSymbolEntity e) {
        return new SavedSymbolDto(
                e.getId(), e.getName(), e.getStandard(), e.getSidc20(),
                Map.copyOf(e.getAmplifiers()), List.copyOf(e.getTags()),
                e.getCategory(), e.getNotes(), e.getOwnerId(), e.getOwnerUsername(),
                e.isSystemPreset(), e.getCreatedAt(), e.getUpdatedAt()
        );
    }
}
