package com.bluefoxhost.core;

import com.bluefoxhost.core.api.InvocationContext;
import com.bluefoxhost.core.api.ToolRequest;
import com.bluefoxhost.core.api.ToolResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ToolHandlersTest {
    private final DefaultXenoToolsFacade facade = DefaultXenoToolsFacade.standard();

    @ParameterizedTest
    @CsvSource({
            "sha256,SHA-256,ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            "sha1,SHA-1,a9993e364706816aba3e25717850c26c9cd0d89d",
            "md5,MD5,900150983cd24fb0d6963f7d28e17f72",
            "sha512,SHA-512,ddaf35a193617abacc417349ae20413112e6fa4e89a97ea20a9eeee64b55d39a2192992a274fc1a836ba3c23a3feebbd454d4423643ce80e2a9ac94fa54ca49f"
    })
    void supportsDocumentedHashAlgorithms(String input, String normalized, String expected) {
        ToolResult result = execute("hash", "", Map.of("text", "abc", "algorithm", input));
        assertTrue(result.ok());
        assertEquals(normalized, result.data().get("algorithm"));
        assertEquals(expected, result.data().get("output"));
    }

    @Test
    void hashDefaultsToSha256AndRejectsUnsupportedAlgorithm() {
        assertEquals("SHA-256", execute("hash", "", Map.of("text", "")).data().get("algorithm"));
        assertError(execute("hash", "", Map.of()), "invalid_input");
        assertError(execute("hash", "", Map.of("text", "x", "algorithm", "nope")), "invalid_input");
    }

    @Test
    void base64HandlesUnicodeAndValidation() {
        ToolResult encoded = execute("base64", "encode", Map.of("text", "🦊 café"));
        assertEquals("🦊 café", execute("base64", "decode",
                Map.of("text", encoded.data().get("output"))).data().get("output"));
        assertError(execute("base64", "decode", Map.of("text", "%%%")), "invalid_input");
        assertError(execute("base64", "unknown", Map.of("text", "x")), "invalid_input");
        assertError(execute("base64", "encode", Map.of("text", "")), "invalid_input");
    }

    @ParameterizedTest
    @CsvSource({
            "'#000000',#000000,0,0,0,0",
            "ffffff,#FFFFFF,255,255,255,16777215",
            "'rgb(88, 101, 242)',#5865F2,88,101,242,5793266",
            "'12, 34, 56',#0C2238,12,34,56,795192"
    })
    void parsesDocumentedColorFormats(
            String input, String hex, int red, int green, int blue, int integer) {
        ToolResult result = execute("color", "", Map.of("value", input));
        assertEquals(hex, result.data().get("hex"));
        assertEquals(red, result.data().get("red"));
        assertEquals(green, result.data().get("green"));
        assertEquals(blue, result.data().get("blue"));
        assertEquals(integer, result.data().get("integer"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "#fff", "#GGGGGG", "256,0,0", "rgb(-1,2,3)", "1,2"})
    void rejectsInvalidColors(String input) {
        assertError(execute("color", "", Map.of("value", input)), "invalid_input");
    }

    @Test
    void passwordHonorsEveryEnabledCharacterGroup() {
        ToolResult result = execute("password", "", Map.of(
                "length", 64, "count", 10,
                "uppercase", true, "lowercase", true, "numbers", true, "symbols", true));
        @SuppressWarnings("unchecked")
        List<String> passwords = (List<String>) result.data().get("passwords");
        assertEquals(10, passwords.size());
        for (String password : passwords) {
            assertEquals(64, password.length());
            assertTrue(password.chars().anyMatch(Character::isUpperCase));
            assertTrue(password.chars().anyMatch(Character::isLowerCase));
            assertTrue(password.chars().anyMatch(Character::isDigit));
            assertTrue(password.chars().anyMatch(character -> !Character.isLetterOrDigit(character)));
            assertFalse(password.matches(".*[01IOl].*"), "configured ambiguous characters should be excluded");
        }
    }

    @Test
    void passwordSupportsSingleGroupAndValidatesBounds() {
        ToolResult numbers = execute("password", "", Map.of(
                "length", 8, "uppercase", false, "lowercase", false, "numbers", true, "symbols", false));
        @SuppressWarnings("unchecked")
        String password = ((List<String>) numbers.data().get("passwords")).getFirst();
        assertTrue(password.matches("[2-9]{8}"));

        assertError(execute("password", "", Map.of("length", 7)), "invalid_input");
        assertError(execute("password", "", Map.of("length", 129)), "invalid_input");
        assertError(execute("password", "", Map.of("count", 0)), "invalid_input");
        assertError(execute("password", "", Map.of("count", 11)), "invalid_input");
        assertError(execute("password", "", Map.of(
                "uppercase", false, "lowercase", false, "numbers", false, "symbols", false)), "invalid_input");
    }

    @Test
    void facadeListsToolsRejectsDuplicatesAndStabilizesFailures() {
        assertEquals(5, facade.tools().size());
        assertTrue(facade.tools().containsAll(List.of("base64", "hash", "password", "color", "net")));
        assertError(execute("missing", "", Map.of()), "tool_not_found");

        var throwing = new com.bluefoxhost.core.api.ToolHandler() {
            public String name() { return "throwing"; }
            public ToolResult execute(ToolRequest request, com.bluefoxhost.core.api.InvocationContext context) {
                throw new IllegalStateException("sensitive detail");
            }
        };
        DefaultXenoToolsFacade custom = new DefaultXenoToolsFacade(List.of(throwing));
        ToolResult result = custom.execute(new ToolRequest("throwing", "", Map.of()), InvocationContext.localCli());
        assertError(result, "internal_error");
        assertFalse(result.error().message().contains("sensitive"));
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultXenoToolsFacade(List.of(throwing, throwing)));
    }

    private ToolResult execute(String tool, String operation, Map<String, Object> arguments) {
        return facade.execute(new ToolRequest(tool, operation, arguments), InvocationContext.localCli());
    }

    private static void assertError(ToolResult result, String code) {
        assertFalse(result.ok());
        assertEquals(code, result.error().code());
    }
}
