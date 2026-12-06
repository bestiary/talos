package ua.talos.symbology.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ua.talos.symbology.api.SavedSymbolDto;
import ua.talos.symbology.api.Sidc20;
import ua.talos.symbology.api.SidcTranslationDto;
import ua.talos.symbology.api.SymbologyStandard;
import ua.talos.symbology.internal.service.SymbologyService;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/symbology")
public class SymbologyController {

    private final SymbologyService symbologyService;

    public SymbologyController(SymbologyService symbologyService) {
        this.symbologyService = symbologyService;
    }

    @GetMapping("/validate")
    public Sidc20 validate(@RequestParam(value = "sidc", required = false) String sidc) {
        return symbologyService.validateSidc(sidc);
    }

    @GetMapping("/translations")
    public List<SidcTranslationDto> listTranslations(
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String symbolSet
    ) {
        return symbologyService.listTranslations(scope, symbolSet);
    }

    @PostMapping("/translations")
    @PreAuthorize("hasAnyRole('ADMIN', 'EXCON')")
    public SidcTranslationDto upsertTranslation(
            @Valid @RequestBody UpsertTranslationRequest request,
            HttpServletRequest servletRequest
    ) {
        return symbologyService.upsertTranslation(
                request.scope(),
                request.symbolSet(),
                request.code(),
                request.nameUk(),
                request.nameEn(),
                request.keywordsUk(),
                servletRequest.getRemoteAddr()
        );
    }

    @GetMapping("/symbols")
    public List<SavedSymbolDto> listSymbols(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String symbolSet,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String tag
    ) {
        return symbologyService.listSavedSymbols(q, symbolSet, category, tag);
    }

    @PostMapping("/symbols")
    @ResponseStatus(HttpStatus.CREATED)
    public SavedSymbolDto createSymbol(
            @Valid @RequestBody CreateSymbolRequest request,
            HttpServletRequest servletRequest
    ) {
        return symbologyService.createSavedSymbol(
                request.name(),
                request.standard(),
                request.sidc20(),
                request.amplifiers(),
                request.tags(),
                request.category(),
                request.notes(),
                Boolean.TRUE.equals(request.systemPreset()),
                servletRequest.getRemoteAddr()
        );
    }

    @PutMapping("/symbols/{id}")
    public SavedSymbolDto updateSymbol(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateSymbolRequest request,
            HttpServletRequest servletRequest
    ) {
        return symbologyService.updateSavedSymbol(
                id,
                request.name(),
                request.standard(),
                request.sidc20(),
                request.amplifiers(),
                request.tags(),
                request.category(),
                request.notes(),
                servletRequest.getRemoteAddr()
        );
    }

    @DeleteMapping("/symbols/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSymbol(
            @PathVariable UUID id,
            HttpServletRequest servletRequest
    ) {
        symbologyService.deleteSavedSymbol(id, servletRequest.getRemoteAddr());
    }

    public record UpsertTranslationRequest(
            @NotBlank @Size(max = 32) String scope,
            @Size(max = 4) String symbolSet,
            @NotBlank @Size(max = 32) String code,
            @NotBlank @Size(max = 256) String nameUk,
            @NotBlank @Size(max = 256) String nameEn,
            @Size(max = 512) String keywordsUk
    ) {
    }

    public record CreateSymbolRequest(
            @NotBlank @Size(max = 160) String name,
            SymbologyStandard standard,
            @NotBlank String sidc20,
            Map<String, String> amplifiers,
            List<String> tags,
            @Size(max = 64) String category,
            @Size(max = 512) String notes,
            Boolean systemPreset
    ) {
    }

    public record UpdateSymbolRequest(
            @Size(max = 160) String name,
            SymbologyStandard standard,
            String sidc20,
            Map<String, String> amplifiers,
            List<String> tags,
            @Size(max = 64) String category,
            @Size(max = 512) String notes
    ) {
    }
}
