package dev.labdesk.mapper;

import dev.labdesk.entity.TicketEvent;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface TicketEventMapper {
    int insert(@Param("ticketId") long ticketId, @Param("actorId") long actorId,
               @Param("from") String from, @Param("to") String to, @Param("note") String note);
    List<TicketEvent> findByTicket(@Param("ticketId") long ticketId);
}
