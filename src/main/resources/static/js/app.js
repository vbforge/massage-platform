document.addEventListener('submit', function (e) {
    var msg = e.target && e.target.dataset ? e.target.dataset.confirm : null;
    if (msg && !window.confirm(msg)) {
        e.preventDefault();
    }
});