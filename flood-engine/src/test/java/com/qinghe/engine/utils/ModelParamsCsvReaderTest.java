package com.qinghe.engine.utils;

import com.qinghe.engine.pojo.ModelParams;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ModelParamsCsvReaderTest {

    @TempDir
    Path tempDir;

    private Path sample() throws URISyntaxException {
        return Path.of(getClass().getResource("/params_initial.csv").toURI());
    }

    @Test
    void readsInitialValues() throws Exception {
        ModelParams params = ModelParamsCsvReader.read(sample());
        assertEquals(0.75, params.getK());
        assertEquals(15.0, params.getWum());
        assertEquals(70.0, params.getWlm());
        assertEquals(25.0, params.getWdm());
        assertEquals(0.2, params.getC());
        assertEquals(0.5, params.getB());
        assertEquals(0.02, params.getIm());
        assertEquals(35.0, params.getSm());
        assertEquals(1.5, params.getEx());
        assertEquals(0.35, params.getKi());
        assertEquals(0.1, params.getKg());
        assertEquals(0.55, params.getCs());
        assertEquals(0.5, params.getCi());
        assertEquals(0.95, params.getCg());
        assertEquals(6.0, params.getKe());
        assertEquals(0.3, params.getX());
    }

    @Test
    void readsReorderedRowsWithoutBom() throws Exception {
        List<String> lines = Files.readAllLines(sample());
        lines.set(0, lines.get(0).replace("\uFEFF", ""));
        Collections.reverse(lines.subList(1, lines.size()));
        Path file = Files.write(tempDir.resolve("reordered.csv"), lines);
        assertEquals(ModelParamsCsvReader.read(sample()), ModelParamsCsvReader.read(file));
    }

    @Test
    void usesRangeAndValueFromFile() throws Exception {
        String csv = Files.readString(sample()).replace("0.7~1.1,0.75", "0.6～1.0,0.65");
        Path file = Files.writeString(tempDir.resolve("changed.csv"), csv);
        assertEquals(0.65, ModelParamsCsvReader.read(file).getK());
    }

    @Test
    void rejectsMissingOrDuplicateNames() throws Exception {
        assertInvalid("WUM,", ",", "参数名为空");
        assertInvalid("WUM,", "WLM,", "参数重复：WLM");
        assertInvalid("WUM,", "WM,", "缺少参数：WUM");
    }

    @Test
    void rejectsExtraParameter() throws Exception {
        String csv = Files.readString(sample()) + "\nABC,其他,-,0~1,0.5";
        Path file = Files.writeString(tempDir.resolve("extra.csv"), csv);
        IOException error = assertThrows(IOException.class, () -> ModelParamsCsvReader.read(file));
        assertTrue(error.getMessage().contains("ABC"), error::getMessage);
    }

    @Test
    void checksHeaderAndColumnCount() throws Exception {
        assertInvalid("参数值", "取值", "表头");
        assertInvalid("参考范围", "参数值", "参数值");
        assertInvalid(",0.75", "", "列数");
    }

    @Test
    void rejectsInvalidValues() throws Exception {
        assertInvalid("0.75", "", "K 参数值不能为空");
        assertInvalid("0.75", "abc", "K 参数值格式错误");
        assertInvalid("0.75", "NaN", "不是有限数");
        assertInvalid("0.75", "Infinity", "不是有限数");
    }

    @Test
    void rejectsInvalidRanges() throws Exception {
        assertInvalid("10~25", "10-25", "WUM 参考范围格式错误");
        assertInvalid("10~25", "25~10", "下限大于上限");
        assertInvalid("10~25", "10~", "上限不能为空");
        assertInvalid("10~25", "NaN~25", "不是有限数");
    }

    @Test
    void rejectsValuesOutsideRange() throws Exception {
        assertInvalid("0.75", "0.69", "超出参考范围");
        assertInvalid("0.75", "1.11", "超出参考范围");
    }

    private void assertInvalid(String original, String replacement, String message) throws Exception {
        String csv = Files.readString(sample());
        assertTrue(csv.contains(original));
        Path file = Files.writeString(tempDir.resolve("bad.csv"), csv.replace(original, replacement));
        IOException error = assertThrows(IOException.class, () -> ModelParamsCsvReader.read(file));
        assertTrue(error.getMessage().contains(message), error::getMessage);
    }
}
