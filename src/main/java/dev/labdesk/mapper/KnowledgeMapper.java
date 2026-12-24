package dev.labdesk.mapper;

import dev.labdesk.entity.Knowledge;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface KnowledgeMapper {
    List<Knowledge> findAll();
    int seed(@Param("row") Knowledge row);
}
