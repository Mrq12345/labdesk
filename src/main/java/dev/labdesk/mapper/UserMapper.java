package dev.labdesk.mapper;

import dev.labdesk.entity.LabUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface UserMapper {
    LabUser findByUsername(@Param("username") String username);
    LabUser findById(@Param("id") long id);
    int seed(@Param("row") LabUser row);
}
