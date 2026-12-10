(function () {
    const box = document.getElementById('ownerFields');
    if (!box) return;
    const sync = () => {
        const checked = document.querySelector('input[name=role]:checked');
        const owner = checked && checked.value === 'OWNER';
        box.hidden = !owner;
        box.querySelectorAll('input').forEach(i => i.required = owner);
    };
    document.querySelectorAll('input[name=role]').forEach(r => r.addEventListener('change', sync));
    sync();
})();