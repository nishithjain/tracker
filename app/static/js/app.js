const page = document.body.dataset.page;
const selectedDate = document.body.dataset.date;
const messageElement = document.getElementById('page-message');
let noteSaveTimeout = null;

function showMessage(text, type = 'success') {
    if (!messageElement) return;
    messageElement.textContent = text;
    messageElement.className = `message ${type}`;
    messageElement.classList.remove('hidden');
    window.setTimeout(() => {
        messageElement.classList.add('hidden');
    }, 3000);
}

function buildSectionCard(section) {
    const card = document.createElement('section');
    card.className = 'card section-card';
    const header = document.createElement('div');
    header.className = 'section-header';
    header.innerHTML = `<h2>${section.name}</h2><p>${section.description || ''}</p>`;
    card.appendChild(header);

    section.exercises.forEach((exercise) => {
        const row = document.createElement('div');
        row.className = 'exercise-row';
        if (exercise.completed) {
            row.classList.add('completed');
        }

        const topRow = document.createElement('div');
        topRow.className = 'exercise-top';

        const label = document.createElement('label');
        label.className = 'exercise-label';
        label.innerHTML = `
            <input type="checkbox" data-key="${exercise.exercise_key}" ${exercise.completed ? 'checked' : ''}>
            <div>
                <p class="exercise-name">${exercise.name}</p>
                <p class="exercise-meta">${exercise.target_text}${exercise.per_side ? ' each side' : ''}</p>
            </div>
        `;
        topRow.appendChild(label);

        if (exercise.completed_at) {
            const timestamp = document.createElement('div');
            timestamp.className = 'exercise-meta';
            timestamp.textContent = `Completed ${new Date(exercise.completed_at).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}`;
            topRow.appendChild(timestamp);
        }

        row.appendChild(topRow);

        if (exercise.instructions) {
            const instructions = document.createElement('p');
            instructions.className = 'exercise-instructions';
            instructions.textContent = exercise.instructions;
            row.appendChild(instructions);
        }

        card.appendChild(row);
    });

    return card;
}

async function fetchWorkout(date) {
    const url = `/api/workouts/${date}`;
    const container = document.getElementById('workout-sections');
    try {
        container.innerHTML = '<div class="loading-panel">Loading workout...</div>';
        const response = await fetch(url);
        if (!response.ok) {
            throw new Error('Unable to load workout data.');
        }
        const payload = await response.json();
        if (!payload.success) {
            throw new Error(payload.message || 'Workout load failed.');
        }
        renderWorkout(payload.data);
    } catch (error) {
        container.innerHTML = '<div class="loading-panel">Unable to load workout. Check your connection.</div>';
        showMessage(error.message, 'error');
    }
}

function renderWorkout(data) {
    document.getElementById('workout-status').textContent = data.status.replace('_', ' ').toUpperCase();
    document.getElementById('percent-complete').textContent = `${data.percent_complete}%`;
    document.getElementById('completed-count').textContent = `${data.completed_count}/${data.total_count}`;
    document.getElementById('daily-notes').value = data.notes || '';

    const container = document.getElementById('workout-sections');
    container.innerHTML = '';
    data.sections.forEach((section) => {
        const card = buildSectionCard(section);
        container.appendChild(card);
    });

    attachCheckboxHandlers();
}

function attachCheckboxHandlers() {
    document.querySelectorAll('input[type="checkbox"]').forEach((checkbox) => {
        checkbox.addEventListener('change', async (event) => {
            const exerciseKey = event.target.dataset.key;
            const checked = event.target.checked;
            const row = event.target.closest('.exercise-row');
            if (checked) {
                row?.classList.add('completed');
            } else {
                row?.classList.remove('completed');
            }
            try {
                const response = await fetch(`/api/workouts/${selectedDate}/exercises/${exerciseKey}/toggle`, {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                });
                const payload = await response.json();
                if (!payload.success) {
                    throw new Error(payload.message || 'Update failed.');
                }
                document.getElementById('workout-status').textContent = payload.data.status.replace('_', ' ').toUpperCase();
                document.getElementById('percent-complete').textContent = `${payload.data.percent_complete}%`;
                document.getElementById('completed-count').textContent = `${payload.data.completed_count}/${payload.data.total_count}`;
                showMessage('Exercise updated successfully.');
                fetchWorkout(selectedDate);
            } catch (error) {
                event.target.checked = !checked;
                row?.classList.toggle('completed', !checked);
                showMessage(error.message, 'error');
            }
        });
    });
}

async function updateNotes() {
    const textarea = document.getElementById('daily-notes');
    const notes = textarea.value.trim();
    try {
        const response = await fetch(`/api/workouts/${selectedDate}/notes`, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ notes }),
        });
        const payload = await response.json();
        if (!payload.success) {
            throw new Error(payload.message || 'Unable to save notes.');
        }
        document.getElementById('notes-status').textContent = 'Notes saved.';
        showMessage('Notes saved.', 'success');
    } catch (error) {
        document.getElementById('notes-status').textContent = 'Unable to save notes.';
        showMessage(error.message, 'error');
    }
}

function debounceNotesSave() {
    if (noteSaveTimeout) {
        clearTimeout(noteSaveTimeout);
    }
    noteSaveTimeout = window.setTimeout(updateNotes, 700);
}

async function completeAll() {
    if (!confirm('Mark all active exercises complete?')) {
        return;
    }
    try {
        const response = await fetch(`/api/workouts/${selectedDate}/complete-all`, { method: 'POST' });
        const payload = await response.json();
        if (!payload.success) {
            throw new Error(payload.message || 'Unable to complete all.');
        }
        showMessage('All exercises marked complete.');
        fetchWorkout(selectedDate);
    } catch (error) {
        showMessage(error.message, 'error');
    }
}

async function resetWorkout() {
    if (!confirm('Reset progress for this day?')) {
        return;
    }
    try {
        const response = await fetch(`/api/workouts/${selectedDate}/reset`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ preserve_notes: true }),
        });
        const payload = await response.json();
        if (!payload.success) {
            throw new Error(payload.message || 'Unable to reset workout.');
        }
        showMessage('Workout reset successfully.');
        fetchWorkout(selectedDate);
    } catch (error) {
        showMessage(error.message, 'error');
    }
}

function registerActions() {
    const notesField = document.getElementById('daily-notes');
    if (notesField) {
        notesField.addEventListener('input', debounceNotesSave);
        notesField.addEventListener('blur', updateNotes);
    }
    const completeAllButton = document.getElementById('mark-all-complete');
    if (completeAllButton) {
        completeAllButton.addEventListener('click', completeAll);
    }
    const resetButton = document.getElementById('reset-workout');
    if (resetButton) {
        resetButton.addEventListener('click', resetWorkout);
    }
}

function installServiceWorker() {
    if ('serviceWorker' in navigator) {
        navigator.serviceWorker.register('/service-worker.js').catch(() => {
            console.warn('Service worker registration failed.');
        });
    }
}

function initNavigation() {
    const dateParts = selectedDate.split('-').map(Number);
    const current = new Date(dateParts[0], dateParts[1] - 1, dateParts[2]);
    if (Number.isFinite(current.getTime())) {
        const previous = new Date(current);
        previous.setDate(current.getDate() - 1);
        const next = new Date(current);
        next.setDate(current.getDate() + 1);
        document.getElementById('previous-date').setAttribute('href', `/day/${previous.toISOString().slice(0, 10)}`);
        document.getElementById('next-date').setAttribute('href', `/day/${next.toISOString().slice(0, 10)}`);
    }
}

window.addEventListener('DOMContentLoaded', () => {
    if (page === 'dashboard') {
        fetchWorkout(selectedDate);
        registerActions();
        initNavigation();
        installServiceWorker();
    }
});
