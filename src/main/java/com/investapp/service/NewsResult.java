package com.investapp.service;

import com.investapp.model.NewsItem;
import com.investapp.model.PriceSource;
import java.util.List;

public record NewsResult(List<NewsItem> items, PriceSource source) {}
