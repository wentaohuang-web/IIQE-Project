package com.ruoyi.system.mapper;

import com.ruoyi.system.domain.Goods;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface GoodsMapper {

    List<Goods> selectActiveGoods();

    Goods selectGoodsById(@Param("id") Long id);
}