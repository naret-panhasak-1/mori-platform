package com.mori.home;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mori.home.HomeDtos.AppConfigResponse;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Startup configuration for the mobile app: market features, maintenance mode and version gating. */
@Service
public class AppConfigService {

    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() { };

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public AppConfigService(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public AppConfigResponse get(String marketCode, String appVersion) {
        String code = marketCode == null || marketCode.isBlank() ? "KH" : marketCode.trim().toUpperCase();
        Map<String, Object> versionConfig = versionConfig();
        boolean maintenance = Boolean.TRUE.equals(versionConfig.get("maintenance"));
        String minimum = (String) versionConfig.getOrDefault("minimum", "0.0.0");
        String latest = (String) versionConfig.getOrDefault("latest", minimum);
        boolean hasVersion = appVersion != null && !appVersion.isBlank();
        boolean forceUpdate = hasVersion && VersionUtil.compare(appVersion, minimum) < 0;
        boolean updateAvailable = hasVersion && VersionUtil.compare(appVersion, latest) < 0;

        List<Map<String, Object>> rows = jdbc.queryForList("select code, currency, timezone, default_language, "
                + "features::text as features from markets where code = ? and active = true", code);
        if (rows.isEmpty()) {
            return new AppConfigResponse(code, false, null, null, null, Map.of(), maintenance, minimum, latest,
                    forceUpdate, updateAvailable);
        }
        Map<String, Object> row = rows.get(0);
        return new AppConfigResponse(code, true, (String) row.get("currency"), (String) row.get("timezone"),
                (String) row.get("default_language"), parse((String) row.get("features")), maintenance, minimum,
                latest, forceUpdate, updateAvailable);
    }

    private Map<String, Object> versionConfig() {
        List<String> values = jdbc.queryForList("select value::text from app_config where key = 'app.version'",
                String.class);
        return values.isEmpty() ? Map.of() : parse(values.get(0));
    }

    private Map<String, Object> parse(String json) {
        try {
            return mapper.readValue(json, MAP);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Invalid JSON in configuration", e);
        }
    }
}
