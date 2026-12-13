package com.aquamekong.service.forecast;

import com.aquamekong.client.MlServiceClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import com.aquamekong.client.MlServiceClient.EarlyWarningRerun;
import com.aquamekong.client.MlServiceClient.RerunPoint;
import com.aquamekong.client.MlServiceClient.RerunSeason;
import com.aquamekong.dto.forecast.RerunDto;
import com.aquamekong.exception.MlServiceException;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ForecastAccuracyServiceTest {

    @Mock MlServiceClient mlServiceClient;
    @Mock NamedParameterJdbcTemplate jdbc;

    @Test
    void backtestWindowIsClampedToWhatTheMlServiceAccepts() {
        ForecastAccuracyService service = new ForecastAccuracyService(mlServiceClient, jdbc);

        service.accuracy(5);
        service.accuracy(10_000);

        verify(mlServiceClient).accuracy(30);
        verify(mlServiceClient).accuracy(365);
    }

    @Test
    void rerunKeepsOnlyDaysWithAReadingAndPairsThemWithTheDailyMax() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        LocalDate d1 = today.minusDays(3), d2 = today.minusDays(2);
        when(mlServiceClient.earlyWarningRerun(eq(7L), eq(today.minusDays(90)), eq(today))).thenReturn(new EarlyWarningRerun(true,
                "gb-risk-v2", List.of(new RerunSeason("Mùa khô", today.minusDays(10), today, today.minusDays(11))),
                List.of(new RerunPoint(d1.minusDays(1), d1, 1, 0.4), new RerunPoint(d2.minusDays(3), d2, 3, 0.5),
                        new RerunPoint(today.minusDays(1), today, 1, 0.6))));
        ResultSet rs = mock(ResultSet.class);
        doAnswer(inv -> {
            RowCallbackHandler handler = inv.getArgument(2);
            for (var day : List.of(d1, d2)) {
                when(rs.getObject("day", LocalDate.class)).thenReturn(day);
                when(rs.getDouble("value")).thenReturn(day.equals(d1) ? 0.45 : 0.55);
                handler.processRow(rs);
            }
            return null;
        }).when(jdbc).query(anyString(), any(SqlParameterSource.class), any(RowCallbackHandler.class));

        RerunDto result = new ForecastAccuracyService(mlServiceClient, jdbc).rerun(7L, 500);

        assertThat(result.available()).isTrue();
        assertThat(result.trainedUntil()).isEqualTo(today.minusDays(11));
        assertThat(result.points()).extracting(p -> p.forecastDate() + ":" + p.leadDays() + ":" + p.predicted() + ":" + p.actual())
                .containsExactly(d1 + ":1:0.4:0.45", d2 + ":3:0.5:0.55");
    }

    @Test
    void rerunIsMarkedUnavailableWhenTheMlServiceFails() {
        when(mlServiceClient.earlyWarningRerun(any(), any(), any())).thenThrow(new MlServiceException("down"));

        RerunDto result = new ForecastAccuracyService(mlServiceClient, jdbc).rerun(7L, 90);

        assertThat(result.available()).isFalse();
        assertThat(result.points()).isEmpty();
        verify(jdbc, never()).query(anyString(), any(SqlParameterSource.class), any(RowCallbackHandler.class));
    }
}
