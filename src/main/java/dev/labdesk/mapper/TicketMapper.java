package dev.labdesk.mapper;

import dev.labdesk.entity.GeneratedId;
import dev.labdesk.entity.Ticket;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface TicketMapper {
    Ticket findById(@Param("id") long id);
    List<Ticket> list(@Param("userId") Long userId);
    int insert(@Param("generated") GeneratedId generated, @Param("userId") long userId,
               @Param("deviceId") long deviceId, @Param("title") String title,
               @Param("description") String description);
    int transition(@Param("id") long id, @Param("version") int version,
                   @Param("from") String from, @Param("to") String to);
}
