package com.qinghe.engine.utils;

import com.qinghe.engine.pojo.BasinInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BasinInfoCsvReaderTest {

    @TempDir
    Path tempDir;

    private Path sample() throws URISyntaxException {
        return Path.of(getClass().getResource("/basin_info.csv").toURI());
    }

    @Test
    void readsBasinInfo() throws Exception {
        BasinInfo basin = BasinInfoCsvReader.read(sample());
        assertEquals("青河流域（虚拟教学流域）", basin.getBasinName());
        assertEquals(2000.0, basin.getArea());
        assertEquals("青河水文站", basin.getOutlet());
        assertEquals("青河水库（流域中游）", basin.getReservoir());
        assertEquals(6, basin.getStepHours());
        assertEquals(92.6, basin.getFlowCoefficient());
        double coefficient = basin.getArea() / (3.6 * basin.getStepHours());
        assertEquals(Math.round(coefficient * 10) / 10.0, basin.getFlowCoefficient());
        assertEquals(6, basin.getStationCount());
        assertEquals(Map.of("青岭", 0.22, "石林", 0.18, "溪口", 0.15,
                "龙潭", 0.17, "白沙", 0.13, "梅溪", 0.15), basin.getStationWeights());
        assertEquals(List.of(0.15, 0.35, 0.35, 0.15), basin.getEvaporationRatios());
        assertEquals(2023, basin.getYear());
        assertEquals("三水源均为线性水库（CS/CI/CG）", basin.getRoutingMethod());
    }

    @Test
    void readsReorderedRowsWithoutBom() throws Exception {
        List<String> lines = Files.readAllLines(sample());
        lines.set(0, lines.get(0).replace("\uFEFF", ""));
        Collections.reverse(lines.subList(1, lines.size()));
        Path file = Files.write(tempDir.resolve("reordered.csv"), lines);
        assertEquals(BasinInfoCsvReader.read(sample()), BasinInfoCsvReader.read(file));
    }

    @Test
    void usesBasinIntervalForObservationChecks() throws Exception {
        BasinInfo basin = BasinInfoCsvReader.read(sample());
        Path event = Path.of(getClass().getResource("/events/event1.csv").toURI());
        assertEquals(40, ObservationValidator.readStrict(event, basin.getStepHours()).size());
    }

    @Test
    void rejectsMissingOrDuplicateItems() throws Exception {
        assertInvalid("项目,取值", "项目,其他", "表头");
        assertInvalid("流域面积 F", "其他参数", "流域面积");
        assertInvalid("青河水文站", "", "出口断面");
        assertInvalid("水库,", "出口断面,", "项目重复");
    }

    @Test
    void rejectsBadNumbersAndYear() throws Exception {
        assertInvalid("2000", "NaN", "流域面积");
        assertInvalid("92.6", "-1", "流量换算系数");
        assertInvalid("Δt,6,h", "Δt,0,h", "数据时段长");
        assertInvalid("2023年（虚拟）", "年份未知", "数据年份");
    }

    @Test
    void checksStationWeights() throws Exception {
        assertInvalid("青岭0.22", "青岭0.12", "合计");
        assertInvalid("石林0.18", "青岭0.18", "雨量站重复");
        assertInvalid("雨量站数量,6", "雨量站数量,7", "雨量站数量");
        assertInvalid("青岭0.22", "青岭-0.22", "泰森权重");
    }

    @Test
    void checksEvaporationRatios() throws Exception {
        assertInvalid("0.15, 0.35", "-0.15, 0.65", "超出");
        assertInvalid("0.15, 0.35", "0.25, 0.35", "合计");
        assertInvalid("0.15, 0.35", "0.50", "时段数");
    }

    private void assertInvalid(String original, String replacement, String message) throws Exception {
        String content = Files.readString(sample());
        assertTrue(content.contains(original));
        Path file = Files.writeString(tempDir.resolve("bad.csv"), content.replace(original, replacement));
        IOException error = assertThrows(IOException.class, () -> BasinInfoCsvReader.read(file));
        assertTrue(error.getMessage().contains(message), error::getMessage);
    }
}
