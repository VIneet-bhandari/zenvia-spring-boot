const timer = document.querySelector('#countdown');
const duration = Date.parse(timer.dataset.expires) - Date.parse(timer.dataset.now);
const started = performance.now();

function tick() {
    const seconds = Math.max(0, Math.ceil((duration - (performance.now() - started)) / 1000));
    timer.textContent = Math.floor(seconds / 60) + ':' + String(seconds % 60).padStart(2, '0');
    if (seconds === 0) {
        location.reload();
    } else {
        setTimeout(tick, 500);
    }
}

tick();
