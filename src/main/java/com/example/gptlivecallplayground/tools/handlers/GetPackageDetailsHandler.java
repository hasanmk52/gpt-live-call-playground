package com.example.gptlivecallplayground.tools.handlers;

import com.example.gptlivecallplayground.domain.TvPackage;
import com.example.gptlivecallplayground.domain.TvPackageRepository;
import com.example.gptlivecallplayground.tools.ToolException;
import com.example.gptlivecallplayground.tools.ToolHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@Component
public class GetPackageDetailsHandler implements ToolHandler {
    public static final String NAME = "get_package_details";

    private final TvPackageRepository packages;
    private final JsonMapper mapper;

    public GetPackageDetailsHandler(TvPackageRepository packages, JsonMapper mapper) {
        this.packages = packages;
        this.mapper = mapper;
    }

    @Override
    public String toolName() {
        return NAME;
    }

    @Override
    public JsonNode execute(JsonNode arguments) {
        String packageName = arguments.path("package_name").asString().strip();
        TvPackage tvPackage = packages.findWithChannelsByName(packageName)
                .orElseThrow(() -> new ToolException("package_not_found",
                        "No package named '" + packageName + "'. Available packages: "
                                + String.join(", ", packages.findAllNames()) + "."));

        ObjectNode result = mapper.createObjectNode();
        result.put("package", tvPackage.getName());
        result.put("description", tvPackage.getDescription());
        result.put("price", tvPackage.getMonthlyPrice());
        result.put("currency", tvPackage.getCurrency());
        result.put("billing_period", tvPackage.getBillingPeriod());
        result.put("features", tvPackage.getFeatures());
        result.put("channel_count", tvPackage.getChannels().size());
        return result;
    }
}
