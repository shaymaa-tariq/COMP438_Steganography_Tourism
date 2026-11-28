

(function () {
    'use strict';

    /** Shows the chosen file name inside a drop zone, with its size. */
    function wireDropZone(inputId, labelId) {
        var input = document.getElementById(inputId);
        var label = document.getElementById(labelId);
        if (!input || !label) {
            return;
        }
        var zone = input.closest('.drop');

        input.addEventListener('change', function () {
            if (input.files && input.files.length > 0) {
                var f = input.files[0];
                label.textContent = '✓ ' + f.name + '  (' + humanSize(f.size) + ')';
            } else {
                label.textContent = '';
            }
        });

        // Drag and drop straight onto the zone.
        if (zone) {
            ['dragenter', 'dragover'].forEach(function (evt) {
                zone.addEventListener(evt, function (e) {
                    e.preventDefault();
                    zone.classList.add('hover');
                });
            });
            ['dragleave', 'drop'].forEach(function (evt) {
                zone.addEventListener(evt, function (e) {
                    e.preventDefault();
                    zone.classList.remove('hover');
                });
            });
            zone.addEventListener('drop', function (e) {
                if (e.dataTransfer && e.dataTransfer.files.length > 0) {
                    input.files = e.dataTransfer.files;
                    input.dispatchEvent(new Event('change'));
                }
            });
        }
    }

    function humanSize(bytes) {
        if (bytes < 1024) {
            return bytes + ' B';
        }
        if (bytes < 1024 * 1024) {
            return (bytes / 1024).toFixed(1) + ' KB';
        }
        return (bytes / (1024 * 1024)).toFixed(2) + ' MB';
    }

    /** Text-vs-file tabs on the "hide" screen. */
    function wireTabs() {
        var tabs = document.querySelectorAll('.tab');
        if (tabs.length === 0) {
            return;
        }
        tabs.forEach(function (tab) {
            tab.addEventListener('click', function () {
                tabs.forEach(function (t) {
                    t.classList.remove('active');
                    var pane = document.getElementById(t.dataset.target);
                    if (pane) {
                        pane.classList.add('hidden');
                    }
                });
                tab.classList.add('active');
                var active = document.getElementById(tab.dataset.target);
                if (active) {
                    active.classList.remove('hidden');
                }

                // Clear the input that is now hidden so the server sees one
                // unambiguous choice of payload.
                if (tab.dataset.target === 'paneText') {
                    var sf = document.getElementById('secretInput');
                    var sn = document.getElementById('secretName');
                    if (sf) { sf.value = ''; }
                    if (sn) { sn.textContent = ''; }
                } else {
                    var st = document.getElementById('secretText');
                    if (st) { st.value = ''; }
                }
            });
        });
    }

    /** Watermark mode pills - keeps the checked highlight in sync. */
    function wirePills() {
        var pills = document.querySelectorAll('#modePills .pill');
        if (pills.length === 0) {
            return;
        }
        var opacityField = document.getElementById('opacityField');

        function sync() {
            pills.forEach(function (p) {
                var radio = p.querySelector('input[type="radio"]');
                p.classList.toggle('checked', radio.checked);
            });
            var selected = document.querySelector('#modePills input:checked');
            if (opacityField && selected) {
                // The opacity slider only matters when a visible mark is drawn.
                opacityField.classList.toggle('hidden', selected.value === 'INVISIBLE');
            }
        }

        pills.forEach(function (p) {
            p.addEventListener('click', function () {
                var radio = p.querySelector('input[type="radio"]');
                radio.checked = true;
                sync();
            });
        });
        sync();
    }

    /** Live percentage next to the opacity slider. */
    function wireOpacity() {
        var slider = document.getElementById('opacity');
        var readout = document.getElementById('opacityValue');
        if (!slider || !readout) {
            return;
        }
        slider.addEventListener('input', function () {
            readout.textContent = slider.value;
        });
    }

    document.addEventListener('DOMContentLoaded', function () {
        wireDropZone('coverInput', 'coverName');
        wireDropZone('secretInput', 'secretName');
        wireDropZone('stegoInput', 'stegoName');
        wireDropZone('photoInput', 'photoName');
        wireDropZone('verifyInput', 'verifyName');
        wireTabs();
        wirePills();
        wireOpacity();
    });
})();
