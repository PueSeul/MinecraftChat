package com.dudal.minecraftchat.protocol;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ComponentTextTest {
    @Test
    public void translatesInvalidProfileKeyReason() {
        assertEquals(
                "프로필 공개키 서명이 올바르지 않습니다. Microsoft 로그인을 다시 진행해 주세요.",
                ComponentText.plain(Component.translatable(
                        "multiplayer.disconnect.invalid_public_key_signature")));
    }

    @Test
    public void stripsLegacyFormattingCodesFromPlainText() {
        assertEquals(
                "[MVP+] AnSoNcMs 님이 로비에 접속했습니다!",
                ComponentText.plain(Component.text(
                        "§b[MVP§3+§b] AnSoNcMs§f§6 님이 로비에 접속했습니다!")));
    }

    @Test
    public void stripsUppercaseAndHexLegacyFormattingCodes() {
        assertEquals(
                "색상 텍스트",
                ComponentText.plain(Component.text(
                        "§L색상 §x§F§F§A§A§0§0텍스트§R")));
    }

    @Test
    public void keepsInvalidOrIncompleteSectionSigns() {
        assertEquals(
                "가격 §z / 끝§",
                ComponentText.plain(Component.text("가격 §z / 끝§")));
    }

    @Test
    public void translatesAllVanillaChatTypeLayoutsWithArguments() {
        assertEquals("[서버: 저장했습니다]", ComponentText.plain(Component.translatable(
                "chat.type.admin", Component.text("서버"), Component.text("저장했습니다"))));
        assertEquals("<PueSeul> 안녕하세요", ComponentText.plain(Component.translatable(
                "chat.type.text", Component.text("PueSeul"), Component.text("안녕하세요"))));
        assertEquals("* PueSeul 웃었습니다", ComponentText.plain(Component.translatable(
                "chat.type.emote", Component.text("PueSeul"), Component.text("웃었습니다"))));
        assertEquals("-> 관리자 <PueSeul> 확인", ComponentText.plain(Component.translatable(
                "chat.type.team.sent", Component.text("관리자"),
                Component.text("PueSeul"), Component.text("확인"))));
    }

    @Test
    public void translatesNestedChatTypesAndCommonWhisperLayouts() {
        Component nested = Component.text("알림: ").append(Component.translatable(
                "chat.type.announcement", Component.text("서버"), Component.text("재시작")));
        assertEquals("알림: [서버] 재시작", ComponentText.plain(nested));
        assertEquals("Alex에게서 받은 귓속말: 안녕", ComponentText.plain(Component.translatable(
                "commands.message.display.incoming",
                Component.text("Alex"), Component.text("안녕"))));
    }

    @Test
    public void preservesNativeComponentColorsAcrossTranslatedMessages() {
        Component colored = Component.text("[BlockHideAndSeek] ", NamedTextColor.GOLD)
                .append(Component.text("게임 종료까지 1초", NamedTextColor.YELLOW))
                .append(Component.text(" 제한 시간이 끝났습니다!", NamedTextColor.GREEN));

        LegacyText.Parsed parsed = LegacyText.parse(ComponentText.legacy(colored));

        assertTrue(parsed.hadFormatting());
        assertEquals(3, parsed.getRuns().size());
        assertEquals(Integer.valueOf(0xFFAA00), parsed.getRuns().get(0).getColor());
        assertEquals(Integer.valueOf(0xFFFF55), parsed.getRuns().get(1).getColor());
        assertEquals(Integer.valueOf(0x55FF55), parsed.getRuns().get(2).getColor());
    }

    @Test
    public void preservesArgumentColorWhileTranslatingAdminChat() {
        Component message = Component.translatable(
                "chat.type.admin",
                Component.text("test"),
                Component.text("command.teleport.success", NamedTextColor.GREEN));

        String legacy = ComponentText.legacy(message);
        LegacyText.Parsed parsed = LegacyText.parse(legacy);

        assertEquals("[test: 순간이동했습니다.]", parsed.getPlainText());
        assertEquals(Integer.valueOf(0x55FF55), parsed.getRuns().get(1).getColor());
    }

    @Test
    public void translatesModernTeleportResultArguments() {
        assertEquals("Steve을(를) 1, 64, -2(으)로 순간이동시켰습니다",
                ComponentText.plain(Component.translatable(
                        "commands.teleport.success.location.single",
                        Component.text("Steve"), Component.text("1"),
                        Component.text("64"), Component.text("-2"))));
    }

    @Test
    public void translatesEveryBundledVanillaCommandResultIncludingOp() {
        assertEquals(617, KoreanCommandTranslations26_2.size());
        assertEquals("PueSeul을(를) 서버 관리자로 임명했습니다",
                ComponentText.plain(Component.translatable(
                        "commands.op.success", Component.text("PueSeul"))));
        assertEquals("자신의 게임 모드를 크리에이티브 모드로 설정했습니다",
                ComponentText.plain(Component.translatable(
                        "commands.gamemode.success.self",
                        Component.text("gameMode.creative"))));
    }

    @Test
    public void translatesVanillaValueKeysPassedAsPlainArguments() {
        assertEquals(8250, KoreanTranslations26_2.size());
        assertEquals("자신의 게임 모드를 서바이벌 모드로 설정했습니다",
                ComponentText.plain(Component.translatable(
                        "commands.gamemode.success.self",
                        Component.text("gameMode.survival"))));
        assertEquals("난이도가 평화로움으로 설정되었습니다",
                ComponentText.plain(Component.translatable(
                        "commands.difficulty.success",
                        Component.text("options.difficulty.peaceful"))));
        assertEquals("PueSeul에게 속도 증가 효과를 적용했습니다",
                ComponentText.plain(Component.translatable(
                        "commands.effect.give.success.single",
                        Component.text("effect.minecraft.speed"),
                        Component.text("PueSeul"))));
    }

    @Test
    public void translatesStandaloneVanillaKeysButKeepsUnknownText() {
        assertEquals("관전 모드", ComponentText.plain(Component.text("gameMode.spectator")));
        assertEquals("돌", ComponentText.plain(Component.text("block.minecraft.stone")));
        assertEquals("다이아몬드", ComponentText.plain(Component.text("item.minecraft.diamond")));
        assertEquals("크리퍼", ComponentText.plain(Component.text("entity.minecraft.creeper")));
        assertEquals("plugin.custom.value",
                ComponentText.plain(Component.text("plugin.custom.value")));
    }

    @Test
    public void keepsPositionalArgumentsInVanillaCommandTranslations() {
        assertEquals("PueSeul에게 다이아몬드을(를) 3개 지급했습니다",
                ComponentText.plain(Component.translatable(
                        "commands.give.success.single",
                        Component.text("3"), Component.text("다이아몬드"),
                        Component.text("PueSeul"))));
    }
}
