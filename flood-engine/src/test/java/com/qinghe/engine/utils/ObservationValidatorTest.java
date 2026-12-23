package com.qinghe.engine.utils;

import com.qinghe.engine.pojo.Observation;
import com.qinghe.engine.pojo.QualityReport;
import com.qinghe.engine.pojo.QualityReport.QualityIssue;
import org.junit.jupiter.api.Test;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ObservationValidatorTest {

    private static final int STEP_HOURS = 6;

    private Path sample(String name) throws URISyntaxException {
        return Path.of(getClass().getResource("/events/" + name + ".csv").toURI());
    }

    @Test
    void acceptsNormalEvent() throws Exception {
        QualityReport report = ObservationValidator.check(sample("event1"), STEP_HOURS);
        assertTrue(report.isValid());
        assertEquals(40, report.requireValid().size());
        assertEquals(0.0, report.getObservations().get(0).getRainfall());
    }

    @Test
    void distinguishesBlankAndMissingMarkerWithoutChangingData() throws Exception {
        QualityReport report = ObservationValidator.check(sample("event1_缺测"), STEP_HOURS);
        assertFalse(report.isValid());
        assertEquals(40, report.getObservations().size());
        assertEquals(2, report.getIssues().size());
        assertEquals("缺测 | 第18行(2023-06-26 00:00) | P_白沙(mm)：空值", report.getIssues().get(0).toString());
        assertEquals("缺测 | 第30行(2023-06-29 00:00) | 蒸发皿EM(mm)：缺测标记 -999.0",
                report.getIssues().get(1).toString());
        assertNull(report.getObservations().get(16).getBaisha());
        assertEquals(-999.0, report.getObservations().get(28).getEvaporation());
    }

    @Test
    void locatesNegativeStationRainfall() throws Exception {
        QualityReport report = ObservationValidator.check(sample("event1_负值"), STEP_HOURS);
        assertEquals(1, report.getIssues().size());
        assertEquals("负值 | 第20行(2023-06-26 12:00) | P_龙潭(mm)：-2.5", report.getIssues().get(0).toString());
        assertEquals(-2.5, report.getObservations().get(18).getLongtan());
    }

    @Test
    void detectsSkippedAndRepeatedTimeSteps() throws Exception {
        QualityReport report = ObservationValidator.check(sample("event1_乱序"), STEP_HOURS);
        List<QualityIssue> issues = report.getIssues();
        assertEquals(2, issues.size());
        assertTrue(issues.stream().allMatch(issue -> issue.getType().equals("乱序")));
        assertEquals(26, issues.get(0).getLine());
        assertTrue(issues.get(0).getReason().contains("间隔 12 小时"));
        assertEquals(27, issues.get(1).getLine());
        assertTrue(issues.get(1).getReason().contains("重复"));
    }

    @Test
    void strictModeReportsAllIssuesTogether() throws Exception {
        Path file = sample("event1_缺测");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> ObservationValidator.readStrict(file, STEP_HOURS));
        assertTrue(error.getMessage().contains("共 2 处问题"));
        assertTrue(error.getMessage().contains("第18行"));
        assertTrue(error.getMessage().contains("第30行"));
        assertEquals(40, ObservationValidator.readStrict(sample("event1"), STEP_HOURS).size());
    }

    @Test
    void checksAllNineNumericColumns() throws Exception {
        Observation row = ObservationCsvReader.read(sample("event1")).get(0);
        row.setQingling(null);
        row.setShilin(-1.0);
        row.setXikou(-1.0);
        row.setLongtan(-1.0);
        row.setBaisha(-1.0);
        row.setMeixi(-1.0);
        row.setRainfall(-1.0);
        row.setEvaporation(-1.0);
        row.setObservedFlow(-1.0);
        QualityReport report = ObservationValidator.validate(List.of(row), STEP_HOURS);
        assertEquals(9, report.getIssues().size());
        assertEquals(9, report.getIssues().stream().map(QualityIssue::getColumn).distinct().count());
        assertEquals(8, report.getIssues().stream().filter(i -> i.getType().equals("负值")).count());
    }

    @Test
    void checksExactIntervalAndNeverSortsRecords() throws Exception {
        List<Observation> rows = ObservationCsvReader.read(sample("event1")).subList(0, 2);
        LocalDateTime first = rows.get(0).getTime();
        rows.get(1).setTime(first.plusHours(3));
        assertTrue(ObservationValidator.validate(rows, 3).isValid());
        rows.get(1).setTime(first.plusHours(6).plusMinutes(1));
        assertFalse(ObservationValidator.validate(rows, STEP_HOURS).isValid());
        rows.get(1).setTime(first.minusHours(6));
        QualityReport report = ObservationValidator.validate(rows, STEP_HOURS);
        assertTrue(report.getIssues().get(0).getReason().contains("时间回退"));
        assertEquals(first, rows.get(0).getTime());
        assertEquals(first.minusHours(6), rows.get(1).getTime());
    }

    @Test
    void rejectsEmptyInputMissingTimeAndInvalidInterval() throws Exception {
        List<Observation> rows = ObservationCsvReader.read(sample("event1"));
        assertThrows(IllegalArgumentException.class, () -> ObservationValidator.validate(List.of(), STEP_HOURS));
        assertThrows(IllegalArgumentException.class, () -> ObservationValidator.validate(rows, 0));
        rows.get(0).setTime(null);
        assertThrows(IllegalArgumentException.class, () -> ObservationValidator.validate(rows, STEP_HOURS));
    }
}
