package io.github.error1688.dsassistant.config;

import io.github.error1688.dsassistant.DsAssistantMod;
import io.github.error1688.dsassistant.ai.Personality;
import io.github.error1688.dsassistant.chat.ReplyMode;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import org.apache.commons.lang3.tuple.Pair;

import java.util.ArrayList;
import java.util.List;

/**
 * 客户端配置（TOML）。单例访问：{@link #get()}。
 * 字段含义见各 define 的 comment。
 */
@Mod.EventBusSubscriber(modid = DsAssistantMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ClientConfig {

    private static final ClientConfig INSTANCE = create();

    private final ForgeConfigSpec.BooleanValue enabled;
    private final ForgeConfigSpec.EnumValue<ReplyMode> mode;
    private final ForgeConfigSpec.ConfigValue<String> model;
    private final ForgeConfigSpec.EnumValue<Personality> personality;
    private final ForgeConfigSpec.ConfigValue<String> customPrompt;
    private final ForgeConfigSpec.ConfigValue<List<? extends String>> playerList;
    private final ForgeConfigSpec.BooleanValue listIsWhitelist;
    private final ForgeConfigSpec.BooleanValue autoReplyEnabled;
    private final ForgeConfigSpec.IntValue maxTokens;
    private final ForgeConfigSpec.DoubleValue temperature;
    private final ForgeConfigSpec.BooleanValue debug;

    private final ForgeConfigSpec spec;
    private volatile ModConfig loadedConfig;

    private static ClientConfig create() {
        Pair<Holder, ForgeConfigSpec> pair = new ForgeConfigSpec.Builder().configure(Holder::new);
        return new ClientConfig(pair.getLeft(), pair.getRight());
    }

    private ClientConfig(Holder holder, ForgeConfigSpec spec) {
        this.enabled = holder.enabled;
        this.mode = holder.mode;
        this.model = holder.model;
        this.personality = holder.personality;
        this.customPrompt = holder.customPrompt;
        this.playerList = holder.playerList;
        this.listIsWhitelist = holder.listIsWhitelist;
        this.autoReplyEnabled = holder.autoReplyEnabled;
        this.maxTokens = holder.maxTokens;
        this.temperature = holder.temperature;
        this.debug = holder.debug;
        this.spec = spec;
    }

    public static ClientConfig get() {
        return INSTANCE;
    }

    public static ForgeConfigSpec spec() {
        return INSTANCE.spec;
    }

    /** 保存当前配置到磁盘（需先完成加载）。 */
    public void save() {
        ModConfig config = loadedConfig;
        if (config != null) {
            config.save();
        } else {
            DsAssistantMod.LOGGER.warn("客户端配置尚未加载，跳过保存");
        }
    }

    // ---- 各配置项的只读访问器 ----

    public boolean enabled() {
        return enabled.get();
    }

    public ReplyMode mode() {
        return mode.get();
    }

    public String model() {
        return model.get();
    }

    public Personality personality() {
        return personality.get();
    }

    public String customPrompt() {
        return customPrompt.get();
    }

    public boolean autoReplyEnabled() {
        return autoReplyEnabled.get();
    }

    public boolean listIsWhitelist() {
        return listIsWhitelist.get();
    }

    public int maxTokens() {
        return maxTokens.get();
    }

    public double temperature() {
        return temperature.get();
    }

    public boolean debug() {
        return debug.get();
    }

    /**
     * 判断玩家是否在名单限制范围内（名单为空表示不限制）。
     */
    public boolean isPlayerAllowed(String playerName) {
        List<String> list = playerList.get().stream()
                .map(String::valueOf)
                .toList();
        if (list.isEmpty()) {
            return true;
        }
        boolean contains = list.contains(playerName);
        return listIsWhitelist.get() ? contains : !contains;
    }

    // ---- 原始值句柄，仅供 UI 层读写 ----

    public ForgeConfigSpec.BooleanValue enabledValue() {
        return enabled;
    }

    public ForgeConfigSpec.EnumValue<ReplyMode> modeValue() {
        return mode;
    }

    public ForgeConfigSpec.ConfigValue<String> modelValue() {
        return model;
    }

    public ForgeConfigSpec.EnumValue<Personality> personalityValue() {
        return personality;
    }

    public ForgeConfigSpec.ConfigValue<String> customPromptValue() {
        return customPrompt;
    }

    public ForgeConfigSpec.ConfigValue<List<? extends String>> playerListValue() {
        return playerList;
    }

    public ForgeConfigSpec.BooleanValue listIsWhitelistValue() {
        return listIsWhitelist;
    }

    public ForgeConfigSpec.BooleanValue autoReplyEnabledValue() {
        return autoReplyEnabled;
    }

    public ForgeConfigSpec.IntValue maxTokensValue() {
        return maxTokens;
    }

    public ForgeConfigSpec.DoubleValue temperatureValue() {
        return temperature;
    }

    public ForgeConfigSpec.BooleanValue debugValue() {
        return debug;
    }

    @Mod.EventBusSubscriber(modid = DsAssistantMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    private static final class ConfigWatcher {

        @net.minecraftforge.eventbus.api.SubscribeEvent
        public static void onLoaded(ModConfigEvent.Loading event) {
            trackIfClient(event);
        }

        @net.minecraftforge.eventbus.api.SubscribeEvent
        public static void onReloaded(ModConfigEvent.Reloading event) {
            trackIfClient(event);
        }

        private static void trackIfClient(ModConfigEvent event) {
            if (event.getConfig().getType() == ModConfig.Type.CLIENT) {
                INSTANCE.loadedConfig = event.getConfig();
            }
        }
    }

    /** 配置项定义容器（构造期使用）。 */
    private static final class Holder {

        final ForgeConfigSpec.BooleanValue enabled;
        final ForgeConfigSpec.EnumValue<ReplyMode> mode;
        final ForgeConfigSpec.ConfigValue<String> model;
        final ForgeConfigSpec.EnumValue<Personality> personality;
        final ForgeConfigSpec.ConfigValue<String> customPrompt;
        final ForgeConfigSpec.ConfigValue<List<? extends String>> playerList;
        final ForgeConfigSpec.BooleanValue listIsWhitelist;
        final ForgeConfigSpec.BooleanValue autoReplyEnabled;
        final ForgeConfigSpec.IntValue maxTokens;
        final ForgeConfigSpec.DoubleValue temperature;
        final ForgeConfigSpec.BooleanValue debug;

        Holder(ForgeConfigSpec.Builder builder) {
            builder.comment("通用设置").push("general");

            enabled = builder
                    .comment("启用模组")
                    .define("enabled", true);

            mode = builder
                    .comment("模式：AUTO_REPLY 自动回复，CLICKABLE_REPLY 可点击回复")
                    .defineEnum("mode", ReplyMode.AUTO_REPLY);

            model = builder
                    .comment("模型名称，例如 deepseek-chat")
                    .define("model", "deepseek-chat");

            personality = builder
                    .comment("人格预设：PROFESSIONAL_MC（专业 MC 玩家），SUNBA_HUANGPAI（孙吧黄牌），CATGIRL（猫娘），CUSTOM（自定义）")
                    .defineEnum("personality", Personality.PROFESSIONAL_MC);

            customPrompt = builder
                    .comment("当人格为 CUSTOM 时的自定义提示词")
                    .define("customPrompt", "你是一个友好的助手。");

            playerList = builder
                    .comment("玩家名单（用于黑/白名单）")
                    .defineList("playerList", ArrayList::new, it -> it instanceof String);

            listIsWhitelist = builder
                    .comment("true = 白名单（仅这些玩家），false = 黑名单（忽略这些玩家）")
                    .define("listIsWhitelist", false);

            autoReplyEnabled = builder
                    .comment("启用自动回复（仅在自动回复模式下有效）")
                    .define("autoReplyEnabled", true);

            maxTokens = builder
                    .comment("最大回复 token 数")
                    .defineInRange("maxTokens", 200, 1, 2000);

            temperature = builder
                    .comment("温度（0.0 到 2.0）")
                    .defineInRange("temperature", 0.7, 0.0, 2.0);

            debug = builder
                    .comment("调试模式：输出详细日志（API 请求、Key 加载等）")
                    .define("debug", false);

            builder.pop();
        }
    }
}
