package com.dudal.minecraftchat.protocol;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslationArgument;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.List;
import java.util.Map;

final class ComponentText {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('\u00a7')
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    private ComponentText() {}

    static String plain(Component component) {
        String text = LegacyText.strip(legacy(component));
        return switch (text) {
            case "multiplayer.disconnect.invalid_public_key_signature" ->
                    "프로필 공개키 서명이 올바르지 않습니다. Microsoft 로그인을 다시 진행해 주세요.";
            case "multiplayer.disconnect.expired_public_key" ->
                    "프로필 공개키가 만료되었습니다. Microsoft 로그인을 다시 진행해 주세요.";
            default -> text;
        };
    }

    static String legacy(Component component) {
        if (component == null) return "";
        return LEGACY.serialize(translateComponent(component));
    }

    private static Component translateComponent(Component component) {
        Component translated;
        if (component instanceof TranslatableComponent translatable) {
            translated = translate(translatable);
        } else {
            translated = normalizeRawText(component.children(List.of()));
        }
        for (Component child : component.children()) {
            translated = translated.append(translateComponent(child));
        }
        return translated;
    }

    private static Component translate(TranslatableComponent component) {
        String pattern = translationForKey(component.key());
        if (pattern == null || pattern.isBlank()) pattern = component.fallback();
        List<TranslationArgument> arguments = component.arguments();
        Component[] values = new Component[arguments.size()];
        for (int index = 0; index < arguments.size(); index++) {
            Object value = arguments.get(index).value();
            if (value instanceof Component argumentComponent) {
                values[index] = translateComponent(argumentComponent);
            } else if (value instanceof String argumentText) {
                values[index] = translateRawArgument(argumentText);
            } else {
                values[index] = Component.text(String.valueOf(value));
            }
        }

        Component output = Component.empty().style(component.style());
        if (pattern != null && !pattern.isBlank()) {
            return appendPattern(output, pattern, values);
        }
        output = output.append(Component.text(component.key()));
        for (Component value : values) {
            output = output.append(Component.text(" ")).append(value);
        }
        return output;
    }

    private static Component translateRawArgument(String argument) {
        String translated = translationForKey(argument);
        return Component.text(translated == null || translated.isBlank() ? argument : translated);
    }

    private static String translationForKey(String key) {
        String translation = KOREAN_TRANSLATIONS.get(key);
        if (translation == null || translation.isBlank()) {
            translation = KoreanCommandTranslations26_2.get(key);
        }
        if (translation == null || translation.isBlank()) {
            translation = KoreanTranslations26_2.get(key);
        }
        return translation;
    }

    private static Component appendPattern(Component output, String pattern, Component[] values) {
        int cursor = 0;
        int sequentialIndex = 0;
        StringBuilder literal = new StringBuilder();
        while (cursor < pattern.length()) {
            char character = pattern.charAt(cursor);
            if (character != '%' || cursor + 1 >= pattern.length()) {
                literal.append(character);
                cursor++;
                continue;
            }
            if (pattern.charAt(cursor + 1) == '%') {
                literal.append('%');
                cursor += 2;
                continue;
            }

            int tokenStart = cursor;
            int numberStart = ++cursor;
            while (cursor < pattern.length() && Character.isDigit(pattern.charAt(cursor))) {
                cursor++;
            }
            int argumentIndex;
            if (cursor > numberStart && cursor < pattern.length()
                    && pattern.charAt(cursor) == '$') {
                argumentIndex = Integer.parseInt(pattern.substring(numberStart, cursor)) - 1;
                cursor++;
            } else {
                argumentIndex = sequentialIndex++;
                cursor = numberStart;
            }
            if (cursor < pattern.length() && pattern.charAt(cursor) == 's') {
                if (literal.length() > 0) {
                    output = output.append(Component.text(literal.toString()));
                    literal.setLength(0);
                }
                if (argumentIndex >= 0 && argumentIndex < values.length) {
                    output = output.append(values[argumentIndex]);
                } else {
                    output = output.append(Component.text(pattern.substring(tokenStart, cursor + 1)));
                }
                cursor++;
            } else {
                literal.append('%');
                cursor = tokenStart + 1;
            }
        }
        if (literal.length() > 0) {
            output = output.append(Component.text(literal.toString()));
        }
        return output;
    }

    private static Component normalizeRawText(Component component) {
        if (!(component instanceof net.kyori.adventure.text.TextComponent text)) {
            return component;
        }
        String normalized = text.content();
        String exactTranslation = translationForKey(normalized);
        if (exactTranslation != null && !exactTranslation.isBlank()
                && !exactTranslation.contains("%")) {
            normalized = exactTranslation;
        }
        for (Map.Entry<String, String> entry : RAW_TRANSLATIONS.entrySet()) {
            normalized = normalized.replace(entry.getKey(), entry.getValue());
        }
        return text.content(normalized);
    }

    private static final Map<String, String> RAW_TRANSLATIONS = Map.of(
            "command.teleport.success", "순간이동했습니다.",
            "commands.teleport.success", "순간이동했습니다."
    );

    private static final Map<String, String> KOREAN_TRANSLATIONS = Map.ofEntries(
            Map.entry("chat.cannotSend", "대화 메시지를 보낼 수 없습니다"),
            Map.entry("chat.coordinates", "%s, %s, %s"),
            Map.entry("chat.coordinates.tooltip", "순간이동하려면 클릭"),
            Map.entry("chat.copy", "클립보드에 복사"),
            Map.entry("chat.copy.click", "클립보드에 복사하려면 클릭"),
            Map.entry("chat.deleted_marker", "서버가 삭제한 메시지입니다."),
            Map.entry("chat.disabled.chain_broken", "체인이 손상되어 대화 기능이 꺼졌습니다. 다시 접속해 보세요."),
            Map.entry("chat.disabled.expiredProfileKey", "프로필 공개 키가 만료되어 대화 기능이 꺼졌습니다. 다시 접속해 보세요."),
            Map.entry("chat.disabled.invalid_command_signature", "명령어에 예기치 않았거나 누락된 명령어 인수 서명이 있습니다."),
            Map.entry("chat.disabled.invalid_signature", "대화의 서명이 잘못되었습니다. 다시 접속해 보세요."),
            Map.entry("chat.disabled.launcher", "런처 설정에서 대화가 꺼져 있습니다. 메시지를 보낼 수 없습니다."),
            Map.entry("chat.disabled.missingProfileKey", "프로필 공개 키가 없어 대화 기능이 꺼졌습니다. 다시 접속해 보세요."),
            Map.entry("chat.disabled.options", "클라이언트 설정에서 대화가 꺼져 있습니다."),
            Map.entry("chat.disabled.out_of_order_chat", "수신한 대화의 순서가 잘못되었습니다. 시스템 시간이 변경되었나요?"),
            Map.entry("chat.disabled.profile", "계정 설정에서 대화가 금지되어 있습니다. 자세히 알아보려면 '%s'을(를) 다시 누르세요."),
            Map.entry("chat.disabled.profile.moreInfo", "계정 설정에서 대화가 금지되어 있습니다. 메시지를 보내거나 볼 수 없습니다."),
            Map.entry("chat.editBox", "대화"),
            Map.entry("chat.filtered", "서버가 일부를 가림."),
            Map.entry("chat.filtered_full", "서버가 일부 플레이어에게 당신의 메시지를 숨겼습니다."),
            Map.entry("chat.link.confirm", "다음 웹사이트를 여시겠습니까?"),
            Map.entry("chat.link.confirmTrusted", "이 링크를 열거나 클립보드에 복사하시겠습니까?"),
            Map.entry("chat.link.open", "브라우저에서 열기"),
            Map.entry("chat.link.warning", "신뢰하지 않는 사이트는 절대 열지 마십시오!"),
            Map.entry("chat.queue", "[+%s줄 대기 중]"),
            Map.entry("chat.queue.tooltip", "다음 메시지를 표시하려면 클릭"),
            Map.entry("chat.square_brackets", "[%s]"),
            Map.entry("chat.tag.error", "서버가 잘못된 메시지를 보냈습니다."),
            Map.entry("chat.tag.modified", "서버가 수정한 메시지입니다. 원본:"),
            Map.entry("chat.tag.not_secure", "검증할 수 없는 메시지입니다. 신고할 수 없습니다."),
            Map.entry("chat.tag.system", "서버 메시지입니다. 신고할 수 없습니다."),
            Map.entry("chat.tag.system_single_player", "서버 메시지."),
            Map.entry("chat.type.admin", "[%s: %s]"),
            Map.entry("chat.type.advancement.challenge", "%s이(가) %s 도전을 완료했습니다"),
            Map.entry("chat.type.advancement.goal", "%s이(가) %s 목표를 달성했습니다"),
            Map.entry("chat.type.advancement.task", "%s이(가) %s 발전 과제를 달성했습니다"),
            Map.entry("chat.type.announcement", "[%s] %s"),
            Map.entry("chat.type.emote", "* %s %s"),
            Map.entry("chat.type.team.hover", "팀에게 메시지 보내기"),
            Map.entry("chat.type.team.sent", "-> %s <%s> %s"),
            Map.entry("chat.type.team.text", "%s <%s> %s"),
            Map.entry("chat.type.text", "<%s> %s"),
            Map.entry("chat.type.text.narrate", "%s이(가) %s(이)라고 말합니다"),
            Map.entry("chat.validation_error", "대화 검증 오류"),
            Map.entry("commands.message.display.incoming", "%s에게서 받은 귓속말: %s"),
            Map.entry("commands.message.display.outgoing", "%s에게 보낸 귓속말: %s"),
            Map.entry("commands.teleport.invalidPosition", "잘못된 순간이동 위치입니다"),
            Map.entry("commands.teleport.success.entity.multiple", "개체 %s개를 %s에게로 순간이동시켰습니다"),
            Map.entry("commands.teleport.success.entity.single", "%s을(를) %s에게로 순간이동시켰습니다"),
            Map.entry("commands.teleport.success.location.multiple", "개체 %s개를 %s, %s, %s(으)로 순간이동시켰습니다"),
            Map.entry("commands.teleport.success.location.single", "%s을(를) %s, %s, %s(으)로 순간이동시켰습니다"),
            Map.entry("commands.tp.success", "%s을(를) %s에게로 순간이동시켰습니다"),
            Map.entry("commands.tp.success.coordinates", "%s을(를) %s, %s, %s(으)로 순간이동시켰습니다"),
            Map.entry("multiplayer.disconnect.expired_public_key",
                    "프로필 공개키가 만료되었습니다. Microsoft 로그인을 다시 진행해 주세요."),
            Map.entry("multiplayer.disconnect.invalid_public_key_signature",
                    "프로필 공개키 서명이 올바르지 않습니다. Microsoft 로그인을 다시 진행해 주세요."),
            Map.entry("multiplayer.player.joined", "%s이(가) 게임에 참여했습니다"),
            Map.entry("multiplayer.player.joined.renamed", "%s(본래 %s)이(가) 게임에 참여했습니다"),
            Map.entry("multiplayer.player.left", "%s이(가) 게임을 떠났습니다")
    );
}
