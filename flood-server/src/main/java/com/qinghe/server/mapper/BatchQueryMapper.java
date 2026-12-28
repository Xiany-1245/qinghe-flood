package com.qinghe.server.mapper;

import com.qinghe.pojo.entity.ObservationRow;
import com.qinghe.pojo.vo.BatchVO;
import com.qinghe.pojo.vo.QualityIssueVO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface BatchQueryMapper {
    BatchVO detail(long batchId);

    List<BatchVO> batches(Long eventId, String status, long offset, int size);
    int countBatches(Long eventId, String status);

    List<ObservationRow> observations(long batchId, LocalDateTime from, LocalDateTime to,
                                      Integer lineNo, long offset, int size);
    int countObservations(long batchId, LocalDateTime from, LocalDateTime to, Integer lineNo);

    List<QualityIssueVO> issues(Long batchId, Boolean resolved, Boolean blocking, long offset, int size);
    int countIssues(Long batchId, Boolean resolved, Boolean blocking);
}
