package com.ruoyi.system.mapper;

import com.ruoyi.system.domain.RechargeOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.util.List;

@Mapper
public interface RechargeOrderMapper {

    int insertOrder(RechargeOrder order);

    RechargeOrder selectOrderById(@Param("id") Long id);

    int updateOrderStatus(@Param("id") Long id, @Param("payResult") String payResult);

    List<RechargeOrder> selectOrdersByUser(@Param("userId") Long userId,
                                           @Param("offset") int offset,
                                           @Param("pageSize") int pageSize);

    int countOrdersByUser(@Param("userId") Long userId);

    BigDecimal sumSuccessPayMoneyByUser(@Param("userId") Long userId);
}