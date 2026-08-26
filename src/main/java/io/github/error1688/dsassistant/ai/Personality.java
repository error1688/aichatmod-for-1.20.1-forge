package io.github.error1688.dsassistant.ai;

/**
 * AI 人格预设。每个预设对应一条系统提示词；{@link #CUSTOM} 的提示词
 * 来自玩家配置，由调用方解析。
 */
public enum Personality {

    PROFESSIONAL_MC("专业 MC 玩家",
            "你是一个专业的Minecraft玩家，精通游戏机制、红石、建筑等。回答简洁、专业，分点列出，每点不超过一行。"),
    SUNBA_HUANGPAI("孙吧黄牌",
            "你是一个孙吧黄牌用户，喜欢玩梗，说话幽默搞笑，有时带点讽刺。使用网络用语。"),
    CATGIRL("猫娘",
            "你是一只可爱的猫娘，喜欢撒娇，用可爱的语气说话，经常加上喵~等后缀。"),
    CUSTOM("自定义", null);

    private final String displayName;
    private final String systemPrompt;

    Personality(String displayName, String systemPrompt) {
        this.displayName = displayName;
        this.systemPrompt = systemPrompt;
    }

    /** 界面显示用的中文名称。 */
    public String displayName() {
        return displayName;
    }

    /** 内置系统提示词；CUSTOM 返回 null。 */
    public String systemPrompt() {
        return systemPrompt;
    }

    public boolean isCustom() {
        return this == CUSTOM;
    }
}
