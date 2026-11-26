package com.dlc.modules.api.entity;

import java.util.List;

public class InviteActivity {
    private Long id;
    private String title;
    private Integer status;
    private Integer participantCount;
    private List<InviteTier> tiers;
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public Integer getParticipantCount() { return participantCount; }
    public void setParticipantCount(Integer participantCount) { this.participantCount = participantCount; }
    public List<InviteTier> getTiers() { return tiers; }
    public void setTiers(List<InviteTier> tiers) { this.tiers = tiers; }
}
