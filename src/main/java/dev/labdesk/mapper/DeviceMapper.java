package dev.labdesk.mapper;

import dev.labdesk.entity.Device;
import dev.labdesk.entity.GeneratedId;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface DeviceMapper {
    List<Device> findAll();
    Device findById(@Param("id") long id);
    Device findByIdForUpdate(@Param("id") long id);
    int insert(@Param("generated") GeneratedId generated, @Param("name") String name);
    int rename(@Param("id") long id, @Param("name") String name);
    int updateEnabled(@Param("id") long id, @Param("enabled") boolean enabled);
    int seed(@Param("row") Device row);
}
