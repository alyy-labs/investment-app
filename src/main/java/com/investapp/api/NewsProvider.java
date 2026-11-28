package com.investapp.api;

import com.investapp.model.NewsItem;
import java.io.IOException;
import java.util.List;

public interface NewsProvider {
    List<NewsItem> latest() throws IOException;
}
