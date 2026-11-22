package de.rci.shared;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings")
@Tag(name = "settings")
class SettingsController {

    /** Neuer Wert einer Einstellung als Text. */
    record SettingInput(String value) {
    }

    private final Settings settings;
    private final SettingsAudit audit;

    SettingsController(Settings settings, SettingsAudit audit) {
        this.settings = settings;
        this.audit = audit;
    }

    @GetMapping
    Map<String, String> getSettings() {
        return settings.all();
    }

    @PutMapping("/{key}")
    Map<String, String> updateSetting(@PathVariable String key, @RequestBody SettingInput input) {
        String before = settings.all().get(key);
        Map<String, String> after = settings.update(key, input.value());
        audit.changed(key, before, after.get(key));
        return after;
    }
}
