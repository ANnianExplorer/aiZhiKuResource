package com.yzh.aizhikuresourcebackend.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentAddRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentDeleteRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentUpdateRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Comment;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.CommentVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.admin.CommentAdminVO;
import com.yzh.aizhikuresourcebackend.mapper.CommentMapper;
import com.yzh.aizhikuresourcebackend.service.CommentService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;

/**
* @author yzh
* @description 针对表【comment(评论表（逻辑删除）)】的数据库操作Service实现
* @createDate 2026-06-23 15:45:42
*/
@Service
public class CommentServiceImpl extends ServiceImpl<CommentMapper, Comment> implements CommentService{

    @Override
    public CommentVO addComment(Long userId, CommentAddRequest request, HttpServletRequest httpRequest) {
        return null;
    }

    @Override
    public void updateComment(Long userId, CommentUpdateRequest request) {

    }

    @Override
    public void deleteComment(Long userId, CommentDeleteRequest request) {

    }

    @Override
    public Page<CommentVO> getComments(CommentQueryRequest request, Long userId) {
        return null;
    }

    @Override
    public Page<CommentVO> getReplies(CommentQueryRequest request, Long userId) {
        return null;
    }

    @Override
    public Page<CommentVO> getMyComments(Long userId, CommentQueryRequest request) {
        return null;
    }

    @Override
    public Page<CommentAdminVO> getCommentsForAdmin(CommentQueryRequest request) {
        return null;
    }

    @Override
    public void reviewComment(Long commentId, Integer status, String reviewMessage, Long reviewerId) {

    }

    @Override
    public void syncReplyCount() {

    }

    @Override
    public void updateHotScore() {

    }
}




