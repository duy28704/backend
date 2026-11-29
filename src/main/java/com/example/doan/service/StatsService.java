package com.example.doan.service;

import com.example.doan.dto.DashboardStatsDto;

public interface StatsService {
    DashboardStatsDto getDashboardStats();
    DashboardStatsDto getDashboardStats(String startDate, String endDate);
    byte[] exportDashboardStatsToExcel(String startDate, String endDate);
}
