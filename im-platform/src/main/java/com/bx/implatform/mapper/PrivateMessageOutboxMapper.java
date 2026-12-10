package com.bx.implatform.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bx.implatform.entity.PrivateMessageOutbox;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Date;
import java.util.List;

public interface PrivateMessageOutboxMapper extends BaseMapper<PrivateMessageOutbox> {
    //查询可领取任务
    @Select("select * from im.im_private_message_outbox where status=0 or ((( status=2 and next_retry_time<=now(3)) or (status=1 and locked_until<=now(3))) and retry_count<#{maxRetryCount}) order by id limit #{limit} FOR UPDATE SKIP LOCKED")
    List<PrivateMessageOutbox> selectClaimableMessages(@Param("limit") Integer limit,@Param("maxRetryCount")Integer maxRetryCount);

    //领取单条任务
    @Update("update im.im_private_message_outbox set lock_token=#{lockToken} ,next_retry_time = NULL,status =1 ,locked_until=DATE_ADD(NOW(3), INTERVAL #{leaseSeconds} SECOND),retry_count=if(status=0,retry_count,retry_count+1) where id=#{id} and  (status=0 or ((( status=2 and next_retry_time<=now(3)) or (status=1 and locked_until<=now(3))) and retry_count<#{maxRetryCount}))")
    int claimMessage(@Param("id")Long id,@Param("lockToken")String lockToken,@Param("leaseSeconds")Integer leaseSeconds,@Param("maxRetryCount")Integer maxRetryCount);

    @Update("update im.im_private_message_outbox set status=4,lock_token=null,locked_until=null,next_retry_time=null,last_error=#{lastError} where (status in (0,2) or (status=1 and locked_until<=now(3))) and retry_count>=#{maxRetryCount}")
    int checkDead(@Param("maxRetryCount")Integer maxRetryCount,@Param("lastError")String lastError);

    @Update("update im.im_private_message_outbox set status=3,lock_token=null,last_error=null,next_retry_time=null,locked_until=null where id=#{id} and lock_token=#{lockToken} and status=1")
    int markDone(@Param("id")Long id,@Param("lockToken")String lockToken);

    @Update("update im.im_private_message_outbox set status=2,lock_token=null,last_error=#{lastError},next_retry_time=#{nextRetryTime},locked_until=null where id=#{id} and lock_token=#{lockToken} and status=1")
    int markRetry(@Param("id")Long id, @Param("lockToken")String lockToken, @Param("nextRetryTime") Date nextRetryTime, @Param("lastError")String lastError);
}