/**
 * AI Log Analyzer - Frontend Application
 * Gemini-style chat UI with history sidebar
 */

const API_BASE = '/api/analyze';
const POLL_INTERVAL = 2000;
const HISTORY_PAGE_SIZE = 20;

// State
let currentJobId = null;
let historyPage = 0;
let hasMoreHistory = true;
let isLoading = false;
let pollingTimer = null;

// DOM Elements
const sidebar = document.getElementById('sidebar');
const sidebarToggle = document.getElementById('sidebarToggle');
const newChatBtn = document.getElementById('newChatBtn');
const historyList = document.getElementById('historyList');
const loadMoreBtn = document.getElementById('loadMoreBtn');
const welcomeScreen = document.getElementById('welcomeScreen');
const chatMessages = document.getElementById('chatMessages');
const titleInput = document.getElementById('titleInput');
const logInput = document.getElementById('logInput');
const sendBtn = document.getElementById('sendBtn');

// ===========================
// INITIALIZATION
// ===========================
document.addEventListener('DOMContentLoaded', () => {
    initTheme();
    loadHistory();
    setupEventListeners();
    autoResizeTextarea();
});

function initTheme() {
    const saved = localStorage.getItem('theme');
    if (saved) {
        document.documentElement.setAttribute('data-theme', saved);
    }
}

function toggleTheme() {
    const current = document.documentElement.getAttribute('data-theme');
    const next = current === 'light' ? 'dark' : 'light';
    document.documentElement.setAttribute('data-theme', next);
    localStorage.setItem('theme', next);
}

function setupEventListeners() {
    // Send
    sendBtn.addEventListener('click', handleSubmit);
    logInput.addEventListener('keydown', (e) => {
        if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) {
            e.preventDefault();
            handleSubmit();
        }
    });

    // Input state
    logInput.addEventListener('input', updateSendButtonState);
    titleInput.addEventListener('input', updateSendButtonState);

    // New chat
    newChatBtn.addEventListener('click', resetChat);

    // Sidebar toggle (mobile)
    sidebarToggle.addEventListener('click', toggleSidebar);

    // Example chips
    document.querySelectorAll('.chip').forEach(chip => {
        chip.addEventListener('click', () => handleChipClick(chip.dataset.example));
    });

    // Theme toggle
    document.getElementById('themeToggle').addEventListener('click', toggleTheme);

    // Auto-resize textarea
    logInput.addEventListener('input', autoResizeTextarea);
}

function autoResizeTextarea() {
    logInput.style.height = 'auto';
    logInput.style.height = Math.min(logInput.scrollHeight, 200) + 'px';
}

function updateSendButtonState() {
    const hasContent = logInput.value.trim().length > 0;
    sendBtn.classList.toggle('active', hasContent);
    sendBtn.disabled = isLoading;
}

// ===========================
// HISTORY
// ===========================
async function loadHistory(append = false) {
    try {
        const res = await fetch(`${API_BASE}/history?page=${historyPage}&size=${HISTORY_PAGE_SIZE}`);
        const data = await res.json();

        if (!append) {
            historyList.innerHTML = '';
        }

        const items = data.content || [];
        hasMoreHistory = !data.last;

        items.forEach(item => {
            const el = createHistoryItem(item);
            historyList.appendChild(el);
        });

        loadMoreBtn.style.display = hasMoreHistory ? 'block' : 'none';
        loadMoreBtn.onclick = () => {
            historyPage++;
            loadHistory(true);
        };
    } catch (err) {
        console.error('히스토리 로드 실패:', err);
    }
}

function createHistoryItem(item) {
    const el = document.createElement('div');
    el.className = 'history-item';
    if (currentJobId === item.jobId) el.classList.add('active');
    el.dataset.jobId = item.jobId;

    const statusClass = item.status.toLowerCase();
    el.innerHTML = `
        <span class="status-dot ${statusClass}"></span>
        <span class="title">${escapeHtml(item.title || '제목 없음')}</span>
    `;

    el.addEventListener('click', () => loadConversation(item.jobId));
    return el;
}

function highlightHistoryItem(jobId) {
    document.querySelectorAll('.history-item').forEach(el => {
        el.classList.toggle('active', el.dataset.jobId === jobId);
    });
}

// ===========================
// CHAT
// ===========================
function resetChat() {
    currentJobId = null;
    if (pollingTimer) clearInterval(pollingTimer);
    pollingTimer = null;
    isLoading = false;

    welcomeScreen.style.display = 'flex';
    chatMessages.style.display = 'none';
    chatMessages.innerHTML = '';

    titleInput.value = '';
    logInput.value = '';
    titleInput.disabled = false;
    logInput.disabled = false;
    sendBtn.disabled = false;
    autoResizeTextarea();
    updateSendButtonState();

    highlightHistoryItem(null);

    // Mobile: close sidebar
    sidebar.classList.remove('open');
    document.querySelector('.sidebar-overlay')?.remove();
}

async function handleSubmit() {
    const title = titleInput.value.trim();
    const rawText = logInput.value.trim();

    if (!rawText || isLoading) return;

    isLoading = true;
    sendBtn.disabled = true;
    titleInput.disabled = true;
    logInput.disabled = true;

    // Show chat area
    welcomeScreen.style.display = 'none';
    chatMessages.style.display = 'block';
    if (!chatMessages.querySelector('.chat-scroll-container')) {
        chatMessages.innerHTML = '<div class="chat-scroll-container"></div>';
    }

    // Add user message
    addUserMessage(title, rawText);

    // Add loading message
    const loadingId = addLoadingMessage();

    try {
        // Submit analysis
        const res = await fetch(API_BASE, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ title: title || '분석 요청', rawText })
        });

        const data = await res.json();
        currentJobId = data.jobId;

        // Clear input
        titleInput.value = '';
        logInput.value = '';
        autoResizeTextarea();

        // Poll for result
        pollResult(currentJobId, loadingId);

        // Refresh history
        historyPage = 0;
        loadHistory();

    } catch (err) {
        console.error('분석 요청 실패:', err);
        removeLoading(loadingId);
        addErrorMessage('분석 요청에 실패했습니다. 서버 연결을 확인해 주세요.');
        isLoading = false;
        sendBtn.disabled = false;
        titleInput.disabled = false;
        logInput.disabled = false;
    }
}

function pollResult(jobId, loadingId) {
    pollingTimer = setInterval(async () => {
        try {
            const res = await fetch(`${API_BASE}/${jobId}`);
            const data = await res.json();

            if (data.status === 'COMPLETED') {
                clearInterval(pollingTimer);
                pollingTimer = null;
                removeLoading(loadingId);
                addResultMessage(data);
                isLoading = false;
                sendBtn.disabled = false;
                titleInput.disabled = false;
                logInput.disabled = false;
                updateSendButtonState();

                // Refresh history to update status
                historyPage = 0;
                loadHistory();
            } else if (data.status === 'FAILED') {
                clearInterval(pollingTimer);
                pollingTimer = null;
                removeLoading(loadingId);
                addErrorMessage('분석에 실패했습니다. 서버 로그를 확인해 주세요.');
                isLoading = false;
                sendBtn.disabled = false;
                titleInput.disabled = false;
                logInput.disabled = false;
                updateSendButtonState();

                historyPage = 0;
                loadHistory();
            }
            // PENDING, PROCESSING: 계속 폴링
        } catch (err) {
            console.error('폴링 실패:', err);
        }
    }, POLL_INTERVAL);
}

async function loadConversation(jobId) {
    if (pollingTimer) clearInterval(pollingTimer);
    pollingTimer = null;

    currentJobId = jobId;
    highlightHistoryItem(jobId);

    welcomeScreen.style.display = 'none';
    chatMessages.style.display = 'block';
    chatMessages.innerHTML = '<div class="chat-scroll-container"></div>';

    // Mobile: close sidebar
    sidebar.classList.remove('open');
    document.querySelector('.sidebar-overlay')?.remove();

    try {
        const res = await fetch(`${API_BASE}/${jobId}`);
        const data = await res.json();

        // Show original user message with title and rawText from API
        addUserMessage(data.title || null, data.rawText || null, !data.rawText);

        if (data.status === 'COMPLETED') {
            addResultMessage(data);
        } else if (data.status === 'FAILED') {
            addErrorMessage('분석에 실패했습니다.');
        } else {
            const loadingId = addLoadingMessage();
            isLoading = true;
            pollResult(jobId, loadingId);
        }
    } catch (err) {
        console.error('대화 로드 실패:', err);
        addErrorMessage('대화를 불러올 수 없습니다.');
    }

    titleInput.disabled = false;
    logInput.disabled = false;
    sendBtn.disabled = false;
    updateSendButtonState();
}

// ===========================
// MESSAGE RENDERING
// ===========================
function getScrollContainer() {
    return chatMessages.querySelector('.chat-scroll-container');
}

function addUserMessage(title, rawText, isHistoryLoad = false) {
    const container = getScrollContainer();
    const msg = document.createElement('div');
    msg.className = 'message user';

    if (isHistoryLoad) {
        msg.innerHTML = `
            <div class="message-avatar">U</div>
            <div class="message-body">
                <div class="message-label">사용자</div>
                <div class="message-content">
                    <em style="color: var(--text-secondary);">이전 분석 요청</em>
                </div>
            </div>
        `;
    } else {
        msg.innerHTML = `
            <div class="message-avatar">U</div>
            <div class="message-body">
                <div class="message-label">사용자</div>
                <div class="message-content">
                    ${title ? `<strong>${escapeHtml(title)}</strong>` : ''}
                    <div class="log-text">${escapeHtml(rawText)}</div>
                </div>
            </div>
        `;
    }

    container.appendChild(msg);
    scrollToBottom();
}

function addLoadingMessage() {
    const container = getScrollContainer();
    const id = 'loading-' + Date.now();
    const msg = document.createElement('div');
    msg.className = 'message assistant';
    msg.id = id;
    msg.innerHTML = `
        <div class="message-avatar">AI</div>
        <div class="message-body">
            <div class="message-label">AI 분석기</div>
            <div class="message-content">
                <div class="loading-dots">
                    <span></span><span></span><span></span>
                </div>
                <span style="color: var(--text-secondary); font-size: 13px;">로그를 분석하고 있습니다...</span>
            </div>
        </div>
    `;
    container.appendChild(msg);
    scrollToBottom();
    return id;
}

function removeLoading(id) {
    const el = document.getElementById(id);
    if (el) el.remove();
}

function addResultMessage(data) {
    const container = getScrollContainer();
    const msg = document.createElement('div');
    msg.className = 'message assistant';

    let html = `
        <div class="message-avatar">AI</div>
        <div class="message-body">
            <div class="message-label">AI 분석기</div>
            <div class="message-content">
    `;

    // Summary
    if (data.summary) {
        html += `<div class="result-summary">${escapeHtml(data.summary)}</div>`;
    }

    // Top causes
    if (data.top_causes && data.top_causes.length > 0) {
        data.top_causes.forEach((cause, idx) => {
            const probPercent = Math.round((cause.probability || 0) * 100);
            const probClass = probPercent >= 70 ? 'prob-high' : probPercent >= 40 ? 'prob-medium' : 'prob-low';
            const causeId = `cause-${Date.now()}-${idx}`;

            html += `
                <div class="cause-card">
                    <div class="cause-header" onclick="toggleCause('${causeId}')">
                        <div class="cause-title">
                            <span>${idx + 1}. ${escapeHtml(cause.title || '')}</span>
                        </div>
                        <div style="display:flex;align-items:center;gap:8px;">
                            <span class="probability-badge ${probClass}">${probPercent}%</span>
                            <svg class="chevron" id="chevron-${causeId}" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg>
                        </div>
                    </div>
                    <div class="cause-body" id="${causeId}">
            `;

            if (cause.why && cause.why.length) {
                html += `
                    <div class="cause-section">
                        <div class="cause-section-label">📋 원인 분석</div>
                        <ul>${cause.why.map(w => `<li>${escapeHtml(w)}</li>`).join('')}</ul>
                    </div>
                `;
            }
            if (cause.quick_checks && cause.quick_checks.length) {
                html += `
                    <div class="cause-section">
                        <div class="cause-section-label">⚡ 빠른 확인</div>
                        <ul>${cause.quick_checks.map(c => `<li>${escapeHtml(c)}</li>`).join('')}</ul>
                    </div>
                `;
            }
            if (cause.deep_checks && cause.deep_checks.length) {
                html += `
                    <div class="cause-section">
                        <div class="cause-section-label">🔍 심층 확인</div>
                        <ul>${cause.deep_checks.map(c => `<li>${escapeHtml(c)}</li>`).join('')}</ul>
                    </div>
                `;
            }
            if (cause.citations && cause.citations.length) {
                html += `
                    <div class="cause-section">
                        <div class="cause-section-label">📌 참조 라인</div>
                        <ul>${cause.citations.map(c => `<li>Line ${c.startLine} ~ ${c.endLine}</li>`).join('')}</ul>
                    </div>
                `;
            }

            html += `</div></div>`;
        });
    }

    html += `</div></div>`;
    msg.innerHTML = html;
    container.appendChild(msg);

    // Auto-open first cause
    const firstCause = msg.querySelector('.cause-body');
    if (firstCause) {
        firstCause.classList.add('open');
        const chevron = document.getElementById(`chevron-${firstCause.id}`);
        if (chevron) chevron.classList.add('open');
    }

    scrollToBottom();
}

function addErrorMessage(text) {
    const container = getScrollContainer();
    const msg = document.createElement('div');
    msg.className = 'message assistant';
    msg.innerHTML = `
        <div class="message-avatar">AI</div>
        <div class="message-body">
            <div class="message-label">AI 분석기</div>
            <div class="message-content">
                <div class="status-badge failed">⚠ 오류</div>
                <p>${escapeHtml(text)}</p>
            </div>
        </div>
    `;
    container.appendChild(msg);
    scrollToBottom();
}

// ===========================
// UTILITY
// ===========================
function toggleCause(id) {
    const body = document.getElementById(id);
    const chevron = document.getElementById(`chevron-${id}`);
    if (body) body.classList.toggle('open');
    if (chevron) chevron.classList.toggle('open');
}

function scrollToBottom() {
    requestAnimationFrame(() => {
        chatMessages.scrollTop = chatMessages.scrollHeight;
    });
}

function escapeHtml(text) {
    if (!text) return '';
    const div = document.createElement('div');
    div.textContent = text;
    return div.innerHTML;
}

function toggleSidebar() {
    sidebar.classList.toggle('open');
    let overlay = document.querySelector('.sidebar-overlay');
    if (sidebar.classList.contains('open')) {
        if (!overlay) {
            overlay = document.createElement('div');
            overlay.className = 'sidebar-overlay show';
            overlay.addEventListener('click', () => {
                sidebar.classList.remove('open');
                overlay.remove();
            });
            document.body.appendChild(overlay);
        }
    } else {
        if (overlay) overlay.remove();
    }
}

// Example chip data
function handleChipClick(type) {
    const examples = {
        oom: {
            title: 'OOM 에러 분석',
            log: '2024-01-15 10:23:45.123 ERROR [main] o.s.b.SpringApplication - Application run failed\njava.lang.OutOfMemoryError: Java heap space\n\tat java.base/java.util.Arrays.copyOf(Arrays.java:3512)\n\tat java.base/java.util.ArrayList.grow(ArrayList.java:237)\n2024-01-15 10:23:45.125 FATAL [main] - JVM heap exhausted. Current: -Xmx256m'
        },
        connection: {
            title: 'DB 커넥션 풀 장애',
            log: '2024-01-15 10:24:01.456 ERROR [http-nio-8080-exec-1] c.e.service.UserService - Failed to get DB connection\njava.sql.SQLException: Cannot get a connection, pool error Timeout waiting for idle object\n\tat org.apache.commons.dbcp2.BasicDataSource.getConnection(BasicDataSource.java:1543)\n2024-01-15 10:24:03.012 WARN [http-nio-8080-exec-3] c.e.config.HikariMonitor - Active connections: 50/50, Pending: 23\n2024-01-15 10:24:10.567 FATAL [main] c.e.health.HealthChecker - System health check FAILED: DB connection pool exhausted'
        },
        timeout: {
            title: '타임아웃 에러',
            log: '2024-01-15 14:30:01.234 ERROR [http-nio-8080-exec-5] c.e.service.PaymentService - External API timeout\njava.net.SocketTimeoutException: Read timed out\n\tat java.net.SocketInputStream.socketRead0(Native Method)\n2024-01-15 14:30:01.235 WARN [http-nio-8080-exec-5] c.e.config.CircuitBreaker - Circuit breaker OPEN for payment-service (failures: 5/5)\n2024-01-15 14:30:05.678 ERROR [http-nio-8080-exec-7] c.e.controller.OrderController - Order processing failed: upstream timeout'
        }
    };

    const example = examples[type];
    if (example) {
        titleInput.value = example.title;
        logInput.value = example.log;
        autoResizeTextarea();
        updateSendButtonState();
        logInput.focus();
    }
}
