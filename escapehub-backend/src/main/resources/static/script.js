// Active state (persisted in localStorage so page refresh keeps login/team)
var currentUser = null;    // { id, username, email }
var currentTeam = null;    // { id, name, members }
var missions = [];         // Loaded from PostgreSQL via /api/missions + /puzzles
var sessionsByMission = {}; // missionId -> MissionSessionResponse

var selectedMissionIndex = null;
var selectedStageIndex = 0;
var currentSession = null;
var diaryNotes = [];
var seconds = 0;
var revealedCluesByCode = {}; // puzzle.code -> number of clues revealed
var isSyncing = false;
var freshEvidence = {};   // evidence ids unlocked since the player last opened a stage
var revealedHintsByCode = {}; // puzzle.code -> array of backend hints
var exhaustedHintsByCode = {}; // puzzle.code -> boolean

// -------------------- Persistence helpers --------------------
function saveLocalState() {
    if (currentUser) {
        localStorage.setItem("escapehub_user", JSON.stringify(currentUser));
    } else {
        localStorage.removeItem("escapehub_user");
    }
    if (currentTeam) {
        localStorage.setItem("escapehub_team", JSON.stringify(currentTeam));
    } else {
        localStorage.removeItem("escapehub_team");
    }
}

function restoreLocalState() {
    try {
        var savedUser = localStorage.getItem("escapehub_user");
        var savedTeam = localStorage.getItem("escapehub_team");
        if (savedUser) currentUser = JSON.parse(savedUser);
        if (savedTeam) currentTeam = JSON.parse(savedTeam);
    } catch (e) {
        currentUser = null;
        currentTeam = null;
    }
    renderUserState();
    renderTeamState();
    renderProfile();
    // A saved login opens the hub; otherwise only the welcome/login screen is shown.
    if (currentUser) {
        showPage("hubPage");
    } else {
        currentTeam = null;
        showPage("loginPage");
    }
}

function renderUserState() {
    var el = document.getElementById("currentUser");
    if (currentUser) {
        el.textContent = "Logged in as: " + currentUser.username + " (ID: " + currentUser.id + ")";
    } else {
        el.textContent = "Not logged in";
    }
}

function renderTeamState() {
    var teamNameEl = document.getElementById("teamName");
    var membersEl = document.getElementById("teamMembers");
    if (currentTeam) {
        teamNameEl.textContent = currentTeam.name + " (Team ID: " + currentTeam.id + ")";
        var members = (currentTeam.members || []).map(function (m) {
            return m.username + (m.role ? " (" + m.role + ")" : "");
        });
        membersEl.textContent = members.length > 0 ? "Members: " + members.join(", ") : "";
    } else {
        teamNameEl.textContent = "You are not in a team yet.";
        membersEl.textContent = "";
    }
}

function renderProfile() {
    var profileArea = document.getElementById("profileArea");
    var usernameEl = document.getElementById("profileUsername");
    var idEl = document.getElementById("profileId");
    var teamEl = document.getElementById("profileTeam");
    var welcomeNameEl = document.getElementById("hubWelcomeName");
    var avatarEl = document.getElementById("profileAvatar");

    if (profileArea) profileArea.classList.toggle("hidden", !currentUser);
    if (usernameEl) usernameEl.textContent = currentUser ? currentUser.username : "";
    if (idEl) idEl.textContent = currentUser ? String(currentUser.id) : "";
    if (teamEl) teamEl.textContent = currentTeam ? currentTeam.name : "No team yet";
    if (welcomeNameEl) welcomeNameEl.textContent = currentUser ? currentUser.username : "Investigator";
    if (avatarEl) avatarEl.textContent = currentUser && currentUser.username ? currentUser.username.charAt(0).toUpperCase() : "U";
}

function toggleProfileMenu() {
    var menu = document.getElementById("profileDropdown");
    if (menu) menu.classList.toggle("hidden");
}

function logout() {
    currentUser = null;
    currentTeam = null;
    currentSession = null;
    selectedMissionIndex = null;
    selectedStageIndex = 0;
    sessionsByMission = {};
    revealedCluesByCode = {};
    diaryNotes = [];
    saveLocalState();
    renderUserState();
    renderTeamState();
    renderProfile();

    var menu = document.getElementById("profileDropdown");
    if (menu) menu.classList.add("hidden");

    showPage("loginPage");
    showLogin();
    showMessage("loginMessage", "You have been logged out.");
}

async function extractErrorMessage(response, fallback) {
    try {
        var data = await response.json();
        return data.messege || data.message || data.error || fallback;
    } catch (e) {
        return fallback + " (HTTP " + response.status + ")";
    }
}

function buildPuzzlesUrl(missionId) {
    var url = "/api/missions/" + missionId + "/puzzles";
    var params = [];
    if (currentTeam && currentTeam.id != null) {
        params.push("teamId=" + encodeURIComponent(currentTeam.id));
    }
    if (currentUser && currentUser.id != null) {
        params.push("userId=" + encodeURIComponent(currentUser.id));
    }
    return params.length > 0 ? url + "?" + params.join("&") : url;
}

// -------------------- Navigation --------------------
function showPage(pageId) {
    // Prevent access to game pages before authentication.
    if (pageId !== "loginPage" && !currentUser) {
        pageId = "loginPage";
    }

    var pages = document.getElementsByClassName("page");
    for (var i = 0; i < pages.length; i++) {
        pages[i].classList.add("hidden");
    }

    var target = document.getElementById(pageId);
    if (target) target.classList.remove("hidden");

    var nav = document.getElementById("mainNav");
    if (nav) nav.classList.toggle("hidden", !currentUser);

    // Highlight the nav button of the current page (game screen counts as Missions)
    var navTarget = pageId === "gamePage" ? "missionsPage" : pageId;
    document.querySelectorAll("#mainNav .nav-button").forEach(function (btn) {
        btn.classList.toggle("active", btn.getAttribute("onclick") === "showPage('" + navTarget + "')");
    });

    renderProfile();

    if (pageId === "missionsPage") {
        loadMissions();
    } else if (pageId === "progressPage") {
        updateProgress();
    } else if (pageId === "teamsPage") {
        renderTeamState();
    } else if (pageId === "gamePage" && currentTeam) {
        loadDiary();
        if (currentSession) syncLiveState();
    }
}

// -------------------- Account panel switching --------------------
function showRegister() {
    document.getElementById("loginPanel").classList.add("hidden");
    document.getElementById("registerPanel").classList.remove("hidden");
    showMessage("loginMessage", "");
}

function showLogin() {
    document.getElementById("registerPanel").classList.add("hidden");
    document.getElementById("loginPanel").classList.remove("hidden");
    showMessage("loginMessage", "");
}

// -------------------- Auth (POST /api/auth/login & /register) --------------------
async function login(event) {
    event.preventDefault();
    var username = document.getElementById("loginUsername").value.trim();
    var password = document.getElementById("loginPassword").value;

    if (!username || !password) {
        showMessage("loginMessage", "Please fill in all fields.");
        return;
    }

    try {
        var res = await fetch("/api/auth/login", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ email: username, pass: password })
        });

        if (!res.ok) {
            var errMsg = await extractErrorMessage(res, "Login failed.");
            showMessage("loginMessage", errMsg);
            return;
        }

        var data = await res.json();
        currentUser = {
            id: data.userId,
            username: data.username || username,
            email: data.email
        };
        currentTeam = null;
        currentSession = null;
        revealedCluesByCode = {};
        saveLocalState();
        renderUserState();
        renderTeamState();
        renderProfile();
        document.getElementById("loginPassword").value = "";
        showPage("hubPage");
    } catch (e) {
        showMessage("loginMessage", "Could not connect to backend.");
    }
}

async function register(event) {
    event.preventDefault();
    var username = document.getElementById("registerUsername").value.trim();
    var password = document.getElementById("registerPassword").value;

    if (!username || !password) {
        showMessage("loginMessage", "Please fill in all fields.");
        return;
    }

    try {
        var res = await fetch("/api/auth/register", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ name: username, pass: password })
        });

        if (!res.ok) {
            var errMsg = await extractErrorMessage(res, "Registration failed.");
            showMessage("loginMessage", errMsg);
            return;
        }

        var data = await res.json();
        currentUser = {
            id: data.userId,
            username: data.username || username,
            email: data.email
        };
        currentTeam = null;
        currentSession = null;
        revealedCluesByCode = {};
        saveLocalState();
        renderUserState();
        renderTeamState();
        renderProfile();
        document.getElementById("registerUsername").value = "";
        document.getElementById("registerPassword").value = "";
        showPage("hubPage");
    } catch (e) {
        showMessage("loginMessage", "Could not connect to backend.");
    }
}

// -------------------- Teams (POST /api/teams/create & /join-by-name) --------------------
async function createTeam() {
    if (!currentUser) {
        showMessage("teamMessage", "Please log in or register first.");
        return;
    }
    var name = document.getElementById("newTeamName").value.trim();
    if (!name) {
        showMessage("teamMessage", "Please enter a team name.");
        return;
    }

    try {
        var res = await fetch("/api/teams/create", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ name: name, creatorId: currentUser.id })
        });

        if (!res.ok) {
            var errMsg = await extractErrorMessage(res, "Could not create team.");
            showMessage("teamMessage", errMsg);
            return;
        }

        currentTeam = await res.json();
        currentSession = null;
        sessionsByMission = {};
        revealedCluesByCode = {};
        saveLocalState();
        renderTeamState();
        renderProfile();
        loadDiary();
        showMessage("teamMessage", "Team '" + currentTeam.name + "' created and saved!");
        document.getElementById("newTeamName").value = "";
    } catch (e) {
        showMessage("teamMessage", "Could not connect to backend.");
    }
}

async function joinTeam() {
    if (!currentUser) {
        showMessage("teamMessage", "Please log in or register first.");
        return;
    }
    var name = document.getElementById("joinTeamName").value.trim();
    if (!name) {
        showMessage("teamMessage", "Please enter a team name.");
        return;
    }

    try {
        var res = await fetch("/api/teams/join-by-name", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ teamName: name, userId: currentUser.id })
        });

        if (!res.ok) {
            var errMsg = await extractErrorMessage(res, "Could not join team.");
            showMessage("teamMessage", errMsg);
            return;
        }

        currentTeam = await res.json();
        currentSession = null;
        sessionsByMission = {};
        revealedCluesByCode = {};
        saveLocalState();
        renderTeamState();
        renderProfile();
        loadDiary();
        showMessage("teamMessage", "Joined team '" + currentTeam.name + "'!");
        document.getElementById("joinTeamName").value = "";
    } catch (e) {
        showMessage("teamMessage", "Could not connect to backend.");
    }
}

// -------------------- Missions & Puzzles (GET /api/missions & /{id}/puzzles) --------------------
async function loadMissions() {
    var list = document.getElementById("missionList");
    list.innerHTML = "<p>Loading missions from database...</p>";

    try {
        var res = await fetch("/api/missions");
        if (!res.ok) throw new Error("Failed to load missions");
        var missionData = await res.json();

        var loaded = [];
        for (var i = 0; i < missionData.length; i++) {
            var m = missionData[i];
            var pRes = await fetch(buildPuzzlesUrl(m.id));
            var puzzles = pRes.ok ? await pRes.json() : [];
            loaded.push({
                id: m.id,
                name: m.title,
                description: m.description || "",
                category: m.category, minPlayers: m.minPlayers, maxPlayers: m.maxPlayers,
                stages: puzzles
            });
        }
        missions = loaded;
        renderMissionList();
        updateProgress();
    } catch (e) {
        list.innerHTML = "<p>Could not load missions from backend.</p>";
    }
}

function renderMissionList() {
    var list = document.getElementById("missionList");
    list.innerHTML = "";

    if (missions.length === 0) {
        list.innerHTML = "<p>No missions found in database.</p>";
        return;
    }

    for (var i = 0; i < missions.length; i++) {
        var mission = missions[i];
        var session = sessionsByMission[mission.id];
        var solvedCount = session && session.solvedPuzzles ? session.solvedPuzzles.length : 0;
        var totalStages = mission.stages.length;

        var panel = document.createElement("div");
        panel.className = "panel mission";

        var title = document.createElement("h3");
        title.textContent = "Mission " + (i + 1) + ": " + mission.name;

        var description = document.createElement("p");
        description.textContent = mission.description;

        var meta = document.createElement("p");
        meta.textContent = [mission.category, totalStages + (totalStages === 1 ? " stage" : " stages"), mission.minPlayers ? (mission.minPlayers === mission.maxPlayers ? mission.minPlayers : mission.minPlayers + "-" + mission.maxPlayers) + (mission.maxPlayers === 1 ? " player" : " players") : ""].filter(Boolean).join(", ");

        var progress = document.createElement("p");
        progress.textContent = "Stages: " + solvedCount + "/" + totalStages +
            (session && session.status === "COMPLETED" ? " (Completed)" : "");

        var button = document.createElement("button");
        button.className = "main-button";
        button.textContent = session ? "Resume Mission" : "Start Mission";

        button.onclick = (function (idx) {
            return function () { selectMission(idx); };
        })(i);

        panel.appendChild(title);
        panel.appendChild(description);
        panel.appendChild(meta);
        panel.appendChild(progress);
        panel.appendChild(button);
        list.appendChild(panel);
    }
}

// -------------------- Session Start & Gameplay --------------------
async function selectMission(index) {
    if (!currentUser) {
        alert("Please log in or register first (Account tab).");
        showPage("loginPage");
        return;
    }
    if (!currentTeam) {
        alert("Please create or join a team first (Teams tab).");
        showPage("teamsPage");
        return;
    }

    var mission = missions[index];
    try {
        // Refresh puzzles with current teamId + userId so Solo/Co-op roles are accurate
        var pRes = await fetch(buildPuzzlesUrl(mission.id));
        if (pRes.ok) {
            mission.stages = await pRes.json();
        }

        var res = await fetch("/api/sessions/start", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ teamId: currentTeam.id, missionId: mission.id })
        });

        if (!res.ok) {
            var errMsg = await extractErrorMessage(res, "Could not start mission session.");
            alert(errMsg);
            return;
        }

        currentSession = await res.json();
        sessionsByMission[mission.id] = currentSession;
        selectedMissionIndex = index;
        selectedStageIndex = 0;
        freshEvidence = {};

        syncTimerFromSession(currentSession);

        document.getElementById("selectedMission").textContent =
            mission.name + " (Session #" + currentSession.id + ")";
        document.getElementById("answerInput").value = "";
        showMessage("answerMessage", "");

        renderRoleBanner();
        loadStages();
        loadDiary();
        updateProgress();
        renderMissionList();
        renderGameChrome();
        showPage("gamePage");
        updateTimer();

        // Open first unlocked & unsolved stage (preferring one recommended for player's role)
        var firstOpen = 0;
        var foundRecommended = false;
        for (var i = 0; i < mission.stages.length; i++) {
            var st = mission.stages[i];
            if (isStageUnlocked(st) && !isStageCompleted(st)) {
                if (st.recommendedForRole) {
                    firstOpen = i;
                    foundRecommended = true;
                    break;
                }
                if (!foundRecommended && firstOpen === 0) {
                    firstOpen = i;
                }
            }
        }
        if (mission.stages.length > 0) {
            openStage(firstOpen);
        }
    } catch (e) {
        alert("Could not connect to backend to start session.");
    }
}

function renderRoleBanner() {
    var banner = document.getElementById("roleBanner");
    if (selectedMissionIndex === null || !missions[selectedMissionIndex] || missions[selectedMissionIndex].stages.length === 0) {
        banner.classList.add("hidden");
        return;
    }

    var meta = missions[selectedMissionIndex].stages[0];
    var mode = meta.mode || "SOLO";
    var teamSize = meta.teamSize || 1;
    var badge = document.getElementById("modeBadge");

    badge.textContent = mode === "COOP" ? ("CO-OP (" + teamSize + " παίκτες)") : "SOLO MODE";
    badge.className = "badge " + (mode === "COOP" ? "badge-coop" : "badge-solo");

    document.getElementById("roleName").textContent = "Ρόλος: " + (meta.playerRole || "Ερευνητής");
    document.getElementById("roleDescription").textContent = meta.playerRoleDescription || "";
    banner.classList.remove("hidden");
}

function syncTimerFromSession(session) {
    if (!session) {
        seconds = 0;
        return;
    }
    if (session.status === "COMPLETED" && session.completionTimeSeconds != null) {
        seconds = session.completionTimeSeconds;
        return;
    }
    if (session.startedAt) {
        var startedMs = new Date(session.startedAt).getTime();
        if (!isNaN(startedMs)) {
            var diff = Math.floor((Date.now() - startedMs) / 1000);
            seconds = diff > 0 ? diff : 0;
            return;
        }
    }
    seconds = 0;
}

function isStageCompleted(stage) {
    if (!currentSession || !currentSession.solvedPuzzles) return false;
    return currentSession.solvedPuzzles.indexOf(stage.code) !== -1;
}

function isStageUnlocked(stage) {
    if (isStageCompleted(stage)) return true;
    if (!stage.requiredClues || stage.requiredClues.length === 0) return true;
    var evidence = (currentSession && currentSession.unlockedEvidence) ? currentSession.unlockedEvidence : [];
    for (var i = 0; i < stage.requiredClues.length; i++) {
        if (evidence.indexOf(stage.requiredClues[i]) === -1) {
            return false;
        }
    }
    return true;
}

function getCollaborativeCount(stage) {
    if (!currentSession || !currentSession.collaborativeContributions) return 0;
    var prefix = stage.id + ":";
    var count = 0;
    for (var i = 0; i < currentSession.collaborativeContributions.length; i++) {
        if (currentSession.collaborativeContributions[i].indexOf(prefix) === 0) {
            count++;
        }
    }
    return count;
}

function hasCurrentUserContributed(stage) {
    if (!currentSession || !currentSession.collaborativeContributions || !currentUser) return false;
    var key = stage.id + ":" + currentUser.id;
    return currentSession.collaborativeContributions.indexOf(key) !== -1;
}

function loadStages() {
    var list = document.getElementById("stageList");
    list.innerHTML = "";
    if (selectedMissionIndex === null) return;

    var stages = missions[selectedMissionIndex].stages;
    for (var i = 0; i < stages.length; i++) {
        var stage = stages[i];
        var completed = isStageCompleted(stage);
        var unlocked = isStageUnlocked(stage);
        var req = stage.requiredContributors || 1;
        var collabCount = getCollaborativeCount(stage);

        var button = document.createElement("button");
        button.className = "stage-button";

        var roleTag = (stage.mode === "COOP" && stage.recommendedForRole && !completed) ? " ★" : "";
        var collabTag = (!completed && unlocked && stage.type === "COLLABORATIVE" && req >= 2)
            ? (" (" + collabCount + "/" + req + ")")
            : "";

        if (completed) {
            button.textContent = "Stage " + (i + 1) + ": " + stage.title + " - Completed";
            button.classList.add("completed");
        } else if (unlocked) {
            button.textContent = "Stage " + (i + 1) + ": " + stage.title + " - Open" + collabTag + roleTag;
            if (stage.mode === "COOP" && stage.recommendedForRole) {
                button.classList.add("recommended");
            }
        } else {
            var needs = stageNeeds(stages, stage).filter(function (n) { return !n.done; }).map(function (n) { return n.label; });
            button.textContent = "Stage " + (i + 1) + ": " + stage.title + " - Locked" + (needs.length > 0 ? " (needs " + needs.join(", ") + ")" : "");
            button.disabled = true;
        }

        if (i === selectedStageIndex) {
            button.classList.add("active-stage");
        }

        button.onclick = (function (idx) {
            return function () { openStage(idx); };
        })(i);

        list.appendChild(button);
    }
}

function renderCollabStatus(stage) {
    var el = document.getElementById("collabStatus");
    var req = stage.requiredContributors || 1;
    if (stage.type !== "COLLABORATIVE" || req < 2) {
        el.classList.add("hidden");
        el.textContent = "";
        document.getElementById("coopPanel").classList.add("hidden");
        return;
    }

    var count = getCollaborativeCount(stage);
    el.classList.remove("hidden");
    if (isStageCompleted(stage)) {
        el.textContent = "Co-op Επιβεβαίωση: " + req + "/" + req + " — Ολοκληρώθηκε!";
    } else if (hasCurrentUserContributed(stage)) {
        el.textContent = "Co-op Επιβεβαίωση: " + count + "/" + req + " — Έχεις επιβεβαιώσει. Αναμονή συμπαίκτη...";
    } else {
        el.textContent = "Co-op Επιβεβαίωση: " + count + "/" + req + " — Απαιτείται υποβολή του σωστού κωδικού από 2 διαφορετικούς παίκτες.";
    }
    renderCoopPanel(stage, req);
}

function openStage(index) {
    var mission = missions[selectedMissionIndex];
    var stage = mission.stages[index];

    if (!isStageUnlocked(stage)) {
        showMessage("answerMessage", "This stage is locked. Complete the required stages first.");
        return;
    }

    selectedStageIndex = index;

    document.getElementById("stageContent").classList.remove("hidden");
    document.getElementById("stageTitle").textContent =
        "Stage " + (index + 1) + " — " + stage.title + " [" + stage.type + "]";
    document.getElementById("stageNumber").textContent =
        (index + 1) + " / " + mission.stages.length;
    document.getElementById("stageDescription").textContent = stage.prompt;

    document.getElementById("answerInput").value = "";
    showMessage("answerMessage", isStageCompleted(stage) ? "Stage already completed!" : "");
    showMessage("clueMessage", "");

    renderCollabStatus(stage);
    renderDeps(stage, mission);
    loadStages();
    loadClues();
    freshEvidence = {};
}

function loadClues() {
    var list = document.getElementById("clueList");
    list.innerHTML = "";
    if (selectedMissionIndex === null) return;

    var stage = missions[selectedMissionIndex].stages[selectedStageIndex];
    var allClues = (stage.clues || []).slice();
    var briefingCount = allClues.length;

    // Also include unlocked evidence gathered from previous stages
    var unlockedEv = (currentSession && currentSession.unlockedEvidence) ? currentSession.unlockedEvidence : [];
    var evMap = stage.evidenceMap || {};
    for (var k = 0; k < unlockedEv.length; k++) {
        var evKey = unlockedEv[k];
        var evText = evMap[evKey] ? evMap[evKey] : ("Unlocked evidence: " + evKey);
        if (allClues.indexOf(evText) === -1) {
            allClues.push((freshEvidence[evKey] ? "[New] " : "[Unlocked] ") + evText);
        }
    }

    stage._displayClues = allClues;

    // Reveal first clue automatically so asymmetric Co-op briefing is visible immediately
    if (revealedCluesByCode[stage.code] == null) {
        revealedCluesByCode[stage.code] = briefingCount > 0 ? 1 : 0;
    }
    var revealedCount = Math.min(revealedCluesByCode[stage.code], briefingCount);
    revealedCluesByCode[stage.code] = revealedCount;

    for (var i = 0; i < allClues.length; i++) {
        var clue = document.createElement("p");
        clue.id = "clue" + i;
        if (i < revealedCount || i >= briefingCount) {
            clue.textContent = "Clue " + (i + 1) + ": " + allClues[i];
            if (i < briefingCount && stage.mode === "COOP" && currentTeam) {
                var share = document.createElement("button");
                share.className = "secondary-button";
                share.textContent = "Share";
                share.style.marginLeft = "8px";
                share.onclick = (function (text) {
                    return function () { postDiaryText("[Clue, Stage " + (selectedStageIndex + 1) + "] " + text); };
                })(allClues[i]);
                clue.appendChild(share);
            }
        } else {
            clue.textContent = "Clue " + (i + 1) + ": Hidden (click Reveal Hint)";
        }
        list.appendChild(clue);
    }

    var backendHints = revealedHintsByCode[stage.code] || [];
    for (var h = 0; h < backendHints.length; h++) {
        var hintEl = document.createElement("p");
        hintEl.className = "small-text";
        hintEl.textContent = "[Hint #" + (h + 1) + "] " + backendHints[h];
        list.appendChild(hintEl);
    }

    renderGameChrome();
}

async function showNextClue() {
    if (selectedMissionIndex === null) return;
    var stage = missions[selectedMissionIndex].stages[selectedStageIndex];
    var clues = stage.clues || [];
    var revealed = revealedCluesByCode[stage.code] || 0;

    if (revealed < clues.length) {
        revealedCluesByCode[stage.code] = revealed + 1;
        loadClues();
        showMessage("clueMessage", "Clue revealed.");
        return;
    }

    if (!currentSession) {
        showMessage("clueMessage", "Start the mission first to request a hint.");
        return;
    }

    var hintBtn = document.getElementById("hintButton");
    if (hintBtn) hintBtn.disabled = true;

    try {
        var res = await fetch("/api/sessions/" + currentSession.id + "/stages/" + stage.id + "/hint", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
                userId: currentUser ? currentUser.id : null,
                authorName: currentUser ? currentUser.username : null
            })
        });

        if (!res.ok) {
            showMessage("clueMessage", "Could not request hint from server.");
            renderGameChrome();
            return;
        }

        var data = await res.json();
        if (data.hint) {
            if (!revealedHintsByCode[stage.code]) revealedHintsByCode[stage.code] = [];
            revealedHintsByCode[stage.code].push(data.hint);
        }
        if (data.exhausted) {
            exhaustedHintsByCode[stage.code] = true;
        }

        var sRes = await fetch("/api/sessions/" + currentSession.id);
        if (sRes.ok) {
            currentSession = await sRes.json();
            sessionsByMission[missions[selectedMissionIndex].id] = currentSession;
        }

        loadClues();
        await loadDiary();
        showMessage("clueMessage", data.message || "Hint unlocked.");
    } catch (e) {
        showMessage("clueMessage", "Failed to contact hint service.");
        renderGameChrome();
    }
}

// -------------------- Submit Answer (POST /api/sessions/{sessionId}/puzzles/{puzzleId}/attempt) --------------------
async function submitAnswer() {
    if (selectedMissionIndex === null || !currentSession) {
        showMessage("answerMessage", "Please select a mission first.");
        return;
    }

    var answer = document.getElementById("answerInput").value.trim();
    if (!answer) {
        showMessage("answerMessage", "Please enter an answer.");
        return;
    }

    var mission = missions[selectedMissionIndex];
    var stage = mission.stages[selectedStageIndex];

    try {
        var res = await fetch(
            "/api/sessions/" + currentSession.id + "/puzzles/" + stage.id + "/attempt",
            {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({
                    userId: currentUser ? currentUser.id : null,
                    answer: answer
                })
            }
        );

        if (res.status === 403) {
            var lockMsg = await extractErrorMessage(res, "This puzzle is locked.");
            showMessage("answerMessage", lockMsg);
            return;
        }

        if (!res.ok) {
            var errMsg = await extractErrorMessage(res, "Attempt failed.");
            showMessage("answerMessage", errMsg);
            return;
        }

        var outcome = await res.json();

        // Always refresh session state when solved OR when a collaborative contribution was recorded
        if (outcome.solved || outcome.collaborativeCount > 0) {
            var before = currentSession;
            var sRes = await fetch("/api/sessions/" + currentSession.id);
            if (sRes.ok) {
                currentSession = await sRes.json();
                markFresh(before, currentSession);
                sessionsByMission[mission.id] = currentSession;
                syncTimerFromSession(currentSession);
            }
        }

        if (outcome.solved) {
            if (outcome.missionComplete) {
                showMessage("answerMessage", "Mission completed! Well done! Time: " + document.getElementById("timer").textContent);
            } else if (outcome.alreadySolved) {
                showMessage("answerMessage", "This stage was already solved.");
            } else {
                var rewardText = "";
                if (outcome.revealedClue && stage.evidenceMap && stage.evidenceMap[outcome.revealedClue]) {
                    rewardText = " Unlocked: " + stage.evidenceMap[outcome.revealedClue];
                }
                showMessage("answerMessage", "Correct answer!" + rewardText);
            }

            renderCollabStatus(stage);
            renderDeps(stage, mission);
            loadStages();
            loadClues();
            renderMissionList();
            updateProgress();
            loadDiary();
        } else {
            if (outcome.message) {
                showMessage("answerMessage", outcome.message);
                renderCollabStatus(stage);
                loadStages();
                loadDiary();
            } else if (stage.type === "COLLABORATIVE") {
                showMessage("answerMessage", "Λάθος κωδικός ή απαιτείται επιβεβαίωση από 2 μέλη της ομάδας.");
            } else {
                showMessage("answerMessage", "Incorrect answer. Try again.");
            }
        }
    } catch (e) {
        showMessage("answerMessage", "Could not connect to backend.");
    }
}

// -------------------- Live Sync Polling (Co-op real-time updates) --------------------
async function syncLiveState() {
    if (isSyncing || selectedMissionIndex === null || !currentSession) return;
    var gameVisible = !document.getElementById("gamePage").classList.contains("hidden");
    if (!gameVisible) return;

    isSyncing = true;
    try {
        var mission = missions[selectedMissionIndex];
        var prevCompleted = currentSession.status === "COMPLETED", prevSession = currentSession;
        var prevEvidenceCount = (currentSession.unlockedEvidence || []).length;
        var prevMode = mission.stages.length > 0 ? mission.stages[0].mode : null;
        var prevTeamSize = mission.stages.length > 0 ? mission.stages[0].teamSize : 1;

        var sRes = await fetch("/api/sessions/" + currentSession.id);
        if (sRes.status === 404) {
            alert("This mission was restarted or abandoned by a teammate.");
            leaveMission(mission, true);
            return;
        }
        if (sRes.ok) {
            currentSession = await sRes.json();
            markFresh(prevSession, currentSession);
            sessionsByMission[mission.id] = currentSession;
            if (currentSession.status === "COMPLETED") {
                syncTimerFromSession(currentSession);
                updateTimer();
            }
        }

        // Also re-check role/mode in case a 2nd teammate just joined the team
        var pRes = await fetch(buildPuzzlesUrl(mission.id));
        if (pRes.ok) {
            mission.stages = await pRes.json();
        }

        var newEvidenceCount = (currentSession.unlockedEvidence || []).length;
        var newMode = mission.stages.length > 0 ? mission.stages[0].mode : null;
        var newTeamSize = mission.stages.length > 0 ? mission.stages[0].teamSize : 1;

        renderRoleBanner();
        loadStages();
        updateProgress();

        if (mission.stages[selectedStageIndex]) {
            var activeStage = mission.stages[selectedStageIndex];
            renderCollabStatus(activeStage);
            if (newEvidenceCount !== prevEvidenceCount || newMode !== prevMode || newTeamSize !== prevTeamSize) {
                renderDeps(activeStage, mission);
                loadClues();
            }
        }

        if (!prevCompleted && currentSession.status === "COMPLETED") {
            showMessage("answerMessage", "Mission completed by your team! Time: " + document.getElementById("timer").textContent);
            renderGameChrome();
        }

        await loadDiary();

        var syncEl = document.getElementById("syncStatus");
        if (syncEl) {
            syncEl.textContent = "Live Sync: " + new Date().toLocaleTimeString();
        }
    } catch (e) {
        // Ignore transient polling errors
    } finally {
        isSyncing = false;
    }
}

setInterval(function () {
    syncLiveState();
}, 2500);

// -------------------- Shared Diary (GET/POST/DELETE /api/diary) --------------------
async function loadDiary() {
    if (!currentTeam) {
        diaryNotes = [];
        displayDiary();
        return;
    }

    try {
        var res = await fetch("/api/diary/team/" + currentTeam.id);
        if (res.ok) {
            diaryNotes = await res.json();
            displayDiary();
        }
    } catch (e) {
        // Keep current list on transient error
    }
}

async function postDiaryText(text) {
    if (!currentTeam || !currentUser) {
        alert("Please log in and join a team before adding diary notes.");
        return false;
    }
    try {
        var res = await fetch("/api/diary", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
                teamId: currentTeam.id,
                authorName: currentUser.username,
                content: text
            })
        });
        if (res.ok) {
            await loadDiary();
            return true;
        }
    } catch (e) {
        alert("Could not save diary note to backend.");
    }
    return false;
}

async function addNote() {
    var text = document.getElementById("diaryInput").value.trim();
    if (!text) return;
    var ok = await postDiaryText(text);
    if (ok) {
        document.getElementById("diaryInput").value = "";
    }
}

async function deleteNote(noteId) {
    try {
        var res = await fetch("/api/diary/" + noteId, { method: "DELETE" });
        if (res.ok) {
            loadDiary();
        }
    } catch (e) {
        alert("Could not delete diary note.");
    }
}

function displayDiary() {
    var list = document.getElementById("diaryList");
    list.innerHTML = "";

    if (!currentTeam) {
        list.innerHTML = "<li>Join or create a team to use the shared diary.</li>";
        return;
    }

    if (diaryNotes.length === 0) {
        list.innerHTML = "<li>No notes yet.</li>";
        return;
    }

    for (var i = 0; i < diaryNotes.length; i++) {
        var entry = diaryNotes[i];
        var item = document.createElement("li");

        var timeStr = entry.createdAt
            ? new Date(entry.createdAt).toLocaleTimeString()
            : "";

        var span = document.createElement("span");
        span.textContent = entry.content + " — " + entry.authorName + (timeStr ? " (" + timeStr + ") " : " ");

        var delBtn = document.createElement("button");
        delBtn.textContent = "Delete";
        delBtn.className = "secondary-button";
        delBtn.style.marginLeft = "8px";
        delBtn.onclick = (function (id) {
            return function () { deleteNote(id); };
        })(entry.id);

        item.appendChild(span);
        item.appendChild(delBtn);
        list.appendChild(item);
    }
}

// -------------------- Progress --------------------
function updateProgress() {
    var total = 0;
    var completed = 0;
    var container = document.getElementById("missionProgress");
    container.innerHTML = "";

    for (var i = 0; i < missions.length; i++) {
        var mission = missions[i];
        var stageCount = mission.stages.length;
        var session = sessionsByMission[mission.id];
        var missionCompleted = session && session.solvedPuzzles ? session.solvedPuzzles.length : 0;

        total += stageCount;
        completed += missionCompleted;

        var p = document.createElement("p");
        p.textContent = mission.name + ": " + missionCompleted + "/" + stageCount + " stages completed" +
            (session && session.status === "COMPLETED" ? " (ESCAPED!)" : "");
        container.appendChild(p);
    }

    document.getElementById("progressText").textContent =
        completed + " of " + total + " stages completed";

    var pct = total > 0 ? Math.round((completed / total) * 100) : 0;
    document.getElementById("progressBar").style.width = pct + "%";
}

// -------------------- Timer --------------------
function updateTimer() {
    var minutes = Math.floor(seconds / 60);
    var remainingSeconds = seconds % 60;
    var mm = minutes < 10 ? "0" + minutes : "" + minutes;
    var ss = remainingSeconds < 10 ? "0" + remainingSeconds : "" + remainingSeconds;
    document.getElementById("timer").textContent = mm + ":" + ss;
}

setInterval(function () {
    var gameVisible = !document.getElementById("gamePage").classList.contains("hidden");
    var isActive = currentSession && currentSession.status !== "COMPLETED";
    if (gameVisible && selectedMissionIndex !== null && isActive) {
        seconds++;
        updateTimer();
    }
}, 1000);

// -------------------- Public API Investigation Tool (GET /api/books/investigate) --------------------
function addApiLine(container, label, value) {
    if (value == null || value === "") return;
    var p = document.createElement("p");
    var strong = document.createElement("strong");
    strong.textContent = label + ": ";
    p.appendChild(strong);
    p.appendChild(document.createTextNode(String(value)));
    container.appendChild(p);
}

async function searchAPI() {
    var searchText = document.getElementById("searchInput").value.trim();
    var container = document.getElementById("searchResult");
    container.innerHTML = "";

    if (!searchText) {
        container.textContent = "Εισήγαγε τίτλο βιβλίου, συγγραφέα ή Wikidata ID (π.χ. Q33977).";
        return;
    }

    container.textContent = "Αναζήτηση σε Open Library & Wikidata...";

    try {
        var res = await fetch("/api/books/investigate?query=" + encodeURIComponent(searchText));
        if (!res.ok) throw new Error("Investigation request failed");
        var data = await res.json();
        container.innerHTML = "";

        if (!data.found) {
            var errP = document.createElement("p");
            errP.className = "message";
            errP.textContent = data.message || "Δεν βρέθηκαν αποτελέσματα.";
            container.appendChild(errP);
            return;
        }

        var card = document.createElement("div");
        card.className = "api-card";

        var summaryParts = [];
        addApiLine(card, "Πηγή", data.source);

        if (data.book) {
            addApiLine(card, "Βιβλίο (Open Library)", data.book.title);
            if (data.book.firstPublishYear != null) {
                addApiLine(card, "Έτος 1ης έκδοσης", data.book.firstPublishYear);
                summaryParts.push(data.book.title + " (" + data.book.firstPublishYear + ")");
            }
            if (data.book.authorNames && data.book.authorNames.length > 0) {
                addApiLine(card, "Συγγραφείς", data.book.authorNames.join(", "));
            }
        }

        if (data.author) {
            addApiLine(card, "Συγγραφέας (Open Library)", data.author.name + " [" + data.author.key + "]");
            if (data.author.birthDate) {
                addApiLine(card, "Γέννηση", data.author.birthDate);
                summaryParts.push(data.author.name + " born " + data.author.birthDate);
            }
            if (data.author.deathDate) {
                addApiLine(card, "Θάνατος", data.author.deathDate);
            }
            if (data.author.wikidataId) {
                addApiLine(card, "Wikidata ID", data.author.wikidataId);
            }
        }

        if (data.person) {
            addApiLine(card, "Οντότητα (Wikidata)", (data.person.name || "") + " [" + data.person.wikidataId + "]");
            if (data.person.placeOfBirth) {
                addApiLine(card, "Τόπος γέννησης (P19)", data.person.placeOfBirth);
                summaryParts.push((data.person.name || data.person.wikidataId) + " P19: " + data.person.placeOfBirth);
            }
        }

        if (currentTeam && currentUser && summaryParts.length > 0) {
            var shareBtn = document.createElement("button");
            shareBtn.type = "button";
            shareBtn.className = "secondary-button";
            shareBtn.textContent = "Αποθήκευση στο Shared Diary";
            shareBtn.onclick = function () {
                postDiaryText("[API] " + summaryParts.join(" | "));
            };
            card.appendChild(shareBtn);
        }

        container.appendChild(card);
    } catch (e) {
        container.textContent = "Αδυναμία σύνδεσης με το backend.";
    }
}

function checkBackend() {
    fetch("/api/test")
        .then(function (response) {
            if (!response.ok) throw new Error("Backend error");
            return response.json();
        })
        .then(function (data) {
            document.getElementById("backendStatus").textContent = data.message || "Backend connected";
            if (data.version) document.getElementById("version").textContent = data.version;
            if (data.branch) document.getElementById("commit").textContent = data.branch;
        })
        .catch(function () {
            document.getElementById("backendStatus").textContent = "Backend not connected";
        });
}

function showMessage(elementId, message) {
    document.getElementById(elementId).textContent = message;
}

// -------------------- Dependencies, co-op panel, mission switcher --------------------
// Evidence a stage gives when solved (field name depends on the puzzle DTO)
function rewardOf(stage) {
    return stage.rewardEvidenceId || stage.rewardClue || stage.rewardEvidence;
}

// What a stage needs first: [{ label, done }]
function stageNeeds(stages, stage) {
    var evidence = (currentSession && currentSession.unlockedEvidence) || [];
    return (stage.requiredClues || []).map(function (id) {
        var from = stages.findIndex(function (s) { return rewardOf(s) === id; });
        return { label: from >= 0 ? "Stage " + (from + 1) : String((stage.evidenceMap || {})[id] || id).slice(0, 40), done: evidence.indexOf(id) !== -1 };
    });
}

function renderDeps(stage, mission) {
    var needs = stageNeeds(mission.stages, stage);
    var reward = rewardOf(stage);
    var opens = [];
    mission.stages.forEach(function (s, i) {
        if (reward && (s.requiredClues || []).indexOf(reward) !== -1) opens.push("Stage " + (i + 1));
    });
    document.getElementById("stageDeps").textContent = "Needs: " +
        (needs.length ? needs.map(function (n) { return (n.done ? "✓ " : "○ ") + n.label; }).join(", ") : "nothing, start here") +
        (opens.length ? "  |  Unlocks: " + opens.join(", ") : "");
}

// Flag evidence that appeared since the last session snapshot
function markFresh(before, after) {
    var old = (before && before.unlockedEvidence) || [];
    (after.unlockedEvidence || []).forEach(function (id) {
        if (old.indexOf(id) === -1) freshEvidence[id] = true;
    });
}

function memberName(id) {
    if (currentUser && String(currentUser.id) === id) return "You";
    var found = ((currentTeam && currentTeam.members) || []).filter(function (m) {
        return String(m.userId != null ? m.userId : m.id) === id;
    })[0];
    return found ? found.username : "Player " + id;
}

// Asymmetric co-op: role card plus one box per required player
function renderCoopPanel(stage, req) {
    var panel = document.getElementById("coopPanel");
    var done = isStageCompleted(stage);
    var ids = ((currentSession && currentSession.collaborativeContributions) || [])
        .filter(function (c) { return c.indexOf(stage.id + ":") === 0; })
        .map(function (c) { return c.substring(stage.id.toString().length + 1); });
    panel.innerHTML = "";
    panel.classList.remove("hidden");

    var title = document.createElement("h3");
    title.textContent = "Your role: " + (stage.playerRole || "Investigator");
    var text = document.createElement("p");
    text.className = "small-text";
    text.textContent = (stage.playerRoleDescription || "Each player sees different clues.") + (stage.mode === "COOP"
        ? " Share your clues with your teammate, then each player submits their key part or confirms the full code."
        : " This stage needs " + req + " players. Share your team name so a teammate can join.");
    panel.appendChild(title);
    panel.appendChild(text);
    for (var i = 0; i < req; i++) {
        var slot = document.createElement("p");
        slot.className = "collab-status";
        slot.textContent = i < ids.length ? "✓ " + memberName(ids[i]) : (done ? "✓ Confirmed" : "Waiting for a player...");
        panel.appendChild(slot);
    }
}

// Hint button label, hint counter, Restart label and the Mission 1 / Mission 2 switcher
function renderGameChrome() {
    var mission = missions[selectedMissionIndex];
    if (!mission) return;
    var stage = mission.stages[selectedStageIndex];
    var localUsed = 0;
    mission.stages.forEach(function (s) { localUsed += Math.max(0, (revealedCluesByCode[s.code] || 0) - 1); });
    var backendUsedTotal = (currentSession && currentSession.hintsUsed != null) ? currentSession.hintsUsed : 0;
    var penaltySec = (currentSession && currentSession.hintPenaltySeconds) ? currentSession.hintPenaltySeconds : 0;
    var totalUsed = Math.max(localUsed, backendUsedTotal);
    document.getElementById("hintCounter").textContent = penaltySec > 0 ? (totalUsed + " (+" + penaltySec + "s)") : totalUsed;
    if (stage) {
        var localLeft = Math.max(0, (stage.clues || []).length - (revealedCluesByCode[stage.code] || 0));
        var backendTotal = stage.hintsCount != null ? stage.hintsCount : 2;
        var backendUsedStage = (revealedHintsByCode[stage.code] || []).length;
        var backendLeft = exhaustedHintsByCode[stage.code] ? 0 : Math.max(0, backendTotal - backendUsedStage);
        var left = localLeft + backendLeft;
        var hint = document.getElementById("hintButton");
        hint.disabled = left === 0;
        hint.textContent = left ? "Reveal Hint (" + left + " left)" : "No more hints";
    }
    document.getElementById("restartButton").textContent =
        currentSession && currentSession.status === "COMPLETED" ? "Play again" : "Restart";

    var box = document.getElementById("missionSwitcher");
    box.innerHTML = "";
    box.classList.toggle("hidden", missions.length < 2);
    missions.forEach(function (m, i) {
        var button = document.createElement("button");
        button.className = "stage-button" + (i === selectedMissionIndex ? " active-stage" : "");
        button.textContent = "Mission " + (i + 1);
        button.title = m.name;
        button.onclick = function () { if (i !== selectedMissionIndex) selectMission(i); };
        box.appendChild(button);
    });
}

// -------------------- Abandon / Restart (needs DELETE /api/sessions/{id} on the backend) --------------------
async function deleteSession() {
    try {
        var res = await fetch("/api/sessions/" + currentSession.id, { method: "DELETE" });
        if (res.ok || res.status === 404) return "deleted";
        return res.status === 405 ? "missing" : "error";
    } catch (e) {
        return "error";
    }
}

function leaveMission(mission, deleted) {
    if (deleted) {
        delete sessionsByMission[mission.id];
        mission.stages.forEach(function (s) { delete revealedCluesByCode[s.code]; delete revealedHintsByCode[s.code]; delete exhaustedHintsByCode[s.code]; });
    }
    currentSession = null;
    selectedMissionIndex = null;
    selectedStageIndex = 0;
    freshEvidence = {};
    document.getElementById("stageContent").classList.add("hidden");
    showPage("missionsPage");
}

async function abandonMission() {
    if (!currentSession || !confirm("Abandon this mission? Your team's progress on it will be deleted for everyone on the team.")) return;
    var mission = missions[selectedMissionIndex];
    isSyncing = true; // pause live sync while the session is deleted
    var result = await deleteSession();
    isSyncing = false;
    if (result === "error") {
        alert("Could not abandon the mission. Try again.");
        return;
    }
    if (result === "missing") alert("The server has no delete endpoint yet, so you only left the mission. Your progress is still saved.");
    leaveMission(mission, result === "deleted");
}

async function restartMission() {
    if (!currentSession || !confirm("Restart this mission? Your team's progress, evidence and timer will be cleared.")) return;
    var index = selectedMissionIndex;
    isSyncing = true;
    var result = await deleteSession();
    isSyncing = false;
    if (result !== "deleted") {
        alert(result === "missing" ? "Restart needs a DELETE /api/sessions/{id} endpoint on the server." : "Could not restart the mission. Try again.");
        return;
    }
    delete sessionsByMission[missions[index].id];
    missions[index].stages.forEach(function (s) { delete revealedCluesByCode[s.code]; delete revealedHintsByCode[s.code]; delete exhaustedHintsByCode[s.code]; });
    currentSession = null;
    selectMission(index);
}

// -------------------- Init --------------------
restoreLocalState();
loadMissions();
loadDiary();
checkBackend();

var profileButton = document.getElementById("profileButton");
if (profileButton) profileButton.addEventListener("click", toggleProfileMenu);

document.addEventListener("click", function (event) {
    var area = document.getElementById("profileArea");
    var menu = document.getElementById("profileDropdown");
    if (area && menu && !area.contains(event.target)) {
        menu.classList.add("hidden");
    }
});

[["answerInput", submitAnswer], ["diaryInput", addNote], ["searchInput", searchAPI]].forEach(function (pair) {
    document.getElementById(pair[0]).addEventListener("keydown", function (e) {
        if (e.key === "Enter") pair[1]();
    });
});