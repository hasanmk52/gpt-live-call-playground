package com.example.gptlivecallplayground.tools.handlers;

import com.example.gptlivecallplayground.domain.Channel;
import com.example.gptlivecallplayground.domain.TvPackage;
import com.example.gptlivecallplayground.domain.TvPackageRepository;
import com.example.gptlivecallplayground.tools.ToolException;
import com.example.gptlivecallplayground.tools.ToolHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.Comparator;

@Component
public class ListPackageChannelsHandler implements ToolHandler {
    public static final String NAME = "list_package_channels";

    private final TvPackageRepository packages;
    private final JsonMapper mapper;

    public ListPackageChannelsHandler(TvPackageRepository packages, JsonMapper mapper) {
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
        result.put("channel_count", tvPackage.getChannels().size());
        ArrayNode channels = result.putArray("channels");
        tvPackage.getChannels().stream()
                .sorted(Comparator.comparing(Channel::getCategory).thenComparing(Channel::getName))
                .forEach(channel -> channels.addObject()
                        .put("name", channel.getName())
                        .put("category", channel.getCategory()));
        return result;
    }
}
