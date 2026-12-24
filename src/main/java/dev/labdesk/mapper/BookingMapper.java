package dev.labdesk.mapper;

import dev.labdesk.entity.Booking;
import dev.labdesk.entity.GeneratedId;
import dev.labdesk.vo.Answers.Slot;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface BookingMapper {
    Booking findById(@Param("id") long id);
    Booking findByRequest(@Param("userId") long userId, @Param("key") String key);
    long countOverlaps(@Param("deviceId") long deviceId, @Param("start") LocalDateTime start,
                       @Param("end") LocalDateTime end);
    int insert(@Param("generated") GeneratedId generated, @Param("userId") long userId,
               @Param("deviceId") long deviceId, @Param("start") LocalDateTime start,
               @Param("end") LocalDateTime end, @Param("key") String key);
    List<Booking> list(@Param("userId") Long userId);
    int cancel(@Param("id") long id, @Param("version") int version);
    List<Slot> findOccupiedSlots(@Param("deviceId") long deviceId, @Param("start") LocalDateTime start,
                                 @Param("end") LocalDateTime end);
    List<Booking> findOwnInRange(@Param("userId") long userId, @Param("start") LocalDateTime start,
                                 @Param("end") LocalDateTime end);
}
