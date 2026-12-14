// 複製回覆內容到剪貼簿
(function () {
  var button = document.getElementById('copyReply');
  if (!button) {
    return;
  }
  button.addEventListener('click', function () {
    navigator.clipboard.writeText(document.getElementById('reply').innerText).then(function () {
      button.textContent = '已複製 ✓';
      setTimeout(function () { button.textContent = '複製回覆內容'; }, 2000);
    });
  });
})();
