require 'json'

package = JSON.parse(File.read(File.join(__dir__, 'package.json')))
Pod::Spec.new do |s|
  s.name = 'FluvetroReactNative'
  s.version = package.fetch('version')
  s.summary = package.fetch('description')
  s.homepage = 'https://github.com/sandroxy/fluvetro'
  s.license = { :type => 'Apache-2.0', :file => 'LICENSE' }
  s.authors = 'Fluvetro contributors'
  s.source = { :git => "#{s.homepage}.git" }
  s.platform = :ios, '15.1'
  s.swift_version = '5.9'
  s.source_files = 'ios/**/*.{swift,mm}'
  install_modules_dependencies(s)
end
