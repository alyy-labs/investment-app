package com.investapp.ui;

import com.investapp.dao.UserDao;
import com.investapp.model.User;
import com.investapp.service.AuthService;
import com.investapp.service.FundsService;
import com.investapp.service.MarketService;
import com.investapp.service.NewsService;
import com.investapp.service.PortfolioService;
import com.investapp.service.TradingService;
import java.util.concurrent.atomic.AtomicReference;

/** The services the screens use, plus the user who is logged in. Built once in Main and shared by all windows. */
public class AppContext {
    public final AuthService authService;
    public final FundsService fundsService;
    public final TradingService tradingService;
    public final PortfolioService portfolioService;
    public final MarketService marketService;
    public final NewsService newsService;
    public final UserDao userDao;

    private final AtomicReference<User> currentUser = new AtomicReference<>();

    public AppContext(AuthService authService, FundsService fundsService, TradingService tradingService,
            PortfolioService portfolioService, MarketService marketService, NewsService newsService,
            UserDao userDao) {
        this.authService = authService;
        this.fundsService = fundsService;
        this.tradingService = tradingService;
        this.portfolioService = portfolioService;
        this.marketService = marketService;
        this.newsService = newsService;
        this.userDao = userDao;
    }

    /** The logged-in user, or null after logout. Its balance is as of the last {@link #refreshUser()}. */
    public User currentUser() {
        return currentUser.get();
    }

    public void setCurrentUser(User user) {
        currentUser.set(user);
    }

    /**
     * Re-reads the current user (and so the balance) from the database. Blocks: call it off the EDT. The fresh copy
     * is stored only if the same user is still logged in, so a refresh that finishes after logout (or after someone
     * else logs in) can never bring the old user back; overlapping refreshes of the same user both store.
     */
    public User refreshUser() {
        User u = currentUser.get();
        if (u == null) {
            throw new IllegalStateException("No user is logged in");
        }
        User fresh = userDao.findById(u.id())
                .orElseThrow(() -> new IllegalStateException("User " + u.username() + " no longer exists"));
        currentUser.updateAndGet(cur -> cur != null && cur.id() == fresh.id() ? fresh : cur);
        return fresh;
    }
}
